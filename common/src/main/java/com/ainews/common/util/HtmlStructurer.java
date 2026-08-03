package com.ainews.common.util;

import com.ainews.common.dto.ContentBlock;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * HTML 正文结构化器。
 *
 * 职责单一: 给定一段 HTML 片段或已定位的正文 DOM 节点, 转换成有序的
 * {@link ContentBlock} 列表(段落/标题/图片/引用/代码/列表), 供前端按块自行排版。
 * 不涉及任何网络抓取——抓取与正文定位由 crawler 的 ContentExtractor 负责,
 * 它在拿到正文根节点后委托本类完成结构化。
 *
 * 下沉到 common 的原因: crawler(全文型 RSS / 抓取网页)与 api-server(详情接口对
 * content_blocks 为空的历史文章现场结构化)都需要这套逻辑, 避免两份重复实现。
 */
@Slf4j
@Component
public class HtmlStructurer {

    /**
     * 把 HTML 片段结构化为块列表。不发网络请求。
     * baseUri 用于把图片相对地址转成绝对地址。
     */
    public List<ContentBlock> structureHtml(String html, String baseUri) {
        if (html == null || html.isBlank()) {
            return List.of();
        }
        try {
            Document doc = Jsoup.parse(html, baseUri == null ? "" : baseUri);
            return structureElement(doc.body());
        } catch (Exception e) {
            log.warn("HTML 结构化失败: {}", e.getMessage());
            return List.of();
        }
    }

    /**
     * 把一个已定位的正文根节点结构化为块列表。
     * (网络抓取路径在 findArticleRoot 拿到容器后调用此方法。)
     */
    public List<ContentBlock> structureElement(Element body) {
        if (body == null) {
            return List.of();
        }
        try {
            // 若容器下没有任何标准块级标签, 正文可能是 div 型(部分全文型 RSS 用 div 分段)或纯文本。
            if (body.select("p, h1, h2, h3, h4, blockquote, pre, li").isEmpty()) {
                // 先快照出"叶子 div"(不含嵌套 div 的 div), 再统一转成段落。
                // 不能边遍历边转: 叶子转 p 后其父 div 会变成"无嵌套 div", 若继续转换会形成
                // <p> 嵌套 <p>, 导致 walk 同时选中内外层、正文重复。
                // 也不能直接把整段包 <p>: HTML 规范不允许 <p> 嵌套 <div>, jsoup 会自动闭合 <p>,
                // 使 div 逃逸、walk 选不到任何块。
                List<Element> leafDivs = new ArrayList<>();
                for (Element div : body.select("div")) {
                    if (div.select("div").isEmpty()) {
                        leafDivs.add(div);
                    }
                }
                if (!leafDivs.isEmpty()) {
                    for (Element div : leafDivs) {
                        div.tagName("p");
                    }
                } else {
                    // 连 div 都没有(扁平文本/仅内联超链接): 整体包一层 <p> 以供遍历解析
                    String innerHtml = body.html();
                    body.html("<p>" + innerHtml + "</p>");
                }
            }
            cleanup(body);
            List<ContentBlock> blocks = new ArrayList<>();
            walk(body, blocks);
            return blocks;
        } catch (Exception e) {
            log.warn("DOM 结构化失败: {}", e.getMessage());
            return List.of();
        }
    }

    /** 移除脚本/样式/导航/广告等噪声节点 */
    private void cleanup(Element root) {
        root.select("script, style, nav, header, footer, aside, form, iframe, noscript, "
                + ".advertisement, .ad, .ads, .share, .related, .comment, .comments, "
                + ".jm-comments, .comment-view, #pll, .jm-comments-none, .side-top10, "
                + ".right-module__container, .newsflash-company, .article-view, .article-header, "
                + ".next-post, .related-posts, .recommendations, .topic_buttons, .reply_content, "
                + ".reply_wrapper, .related-articles, .post-navigation, .next-article, .prev-article").remove();
    }

    /** 遍历正文 DOM, 把感兴趣的元素转为结构化块 */
    private void walk(Element root, List<ContentBlock> blocks) {
        for (Element el : root.select("h1, h2, h3, h4, p, img, blockquote, pre, li")) {
            if (hasProcessedAncestor(el, root)) {
                continue;
            }
            String tag = el.tagName();
            switch (tag) {
                case "h1", "h2", "h3", "h4" -> {
                    String t = el.text().trim();
                    if (!t.isEmpty() && !isBoilerplateText(t)) {
                        int level = Math.min(3, Integer.parseInt(tag.substring(1)));
                        blocks.add(new ContentBlock("heading", t, null, level));
                    }
                }
                case "p", "li" -> {
                    String cleanVal = cleanHtml(el);
                    String rawText = el.text().trim();
                    if (rawText.isEmpty() && "li".equals(tag)) {
                        Element img = el.selectFirst("img");
                        if (img != null) {
                            addImage(img, blocks);
                        }
                    } else if (!rawText.isEmpty() && !cleanVal.isEmpty() && !isBoilerplateText(rawText)) {
                        String type = "li".equals(tag) ? "list" : "paragraph";
                        blocks.add(new ContentBlock(type, cleanVal, null, null));
                    }
                }
                case "img" -> addImage(el, blocks);
                case "blockquote" -> {
                    String cleanVal = cleanHtml(el);
                    if (!cleanVal.isEmpty()) {
                        blocks.add(new ContentBlock("quote", cleanVal, null, null));
                    }
                }
                case "pre" -> {
                    if (isGenuinelyCode(el)) {
                        String t = el.wholeText();
                        if (t != null && !t.isBlank()) {
                            blocks.add(new ContentBlock("code", t.strip(), null, null));
                        }
                    } else {
                        String cleanVal = cleanHtml(el);
                        if (!cleanVal.isEmpty() && !isBoilerplateText(el.text())) {
                            blocks.add(new ContentBlock("paragraph", cleanVal, null, null));
                        }
                    }
                }
                default -> {
                }
            }
        }
    }

    private boolean isBoilerplateText(String text) {
        if (text == null) return false;
        String t = text.trim().toLowerCase();
        return t.equals("下一篇") || t.equals("上一篇") || t.equals("原文链接")
            || t.equals("查看原文") || t.equals("查看全文") || t.equals("阅读全文")
            || t.equals("延伸阅读") || t.equals("相关阅读") || t.equals("相关文章")
            || t.equals("分享到:") || t.equals("分享到") || t.equals("查看完整原文");
    }

    /**
     * 清理 HTML, 保留安全的文本修饰标签。
     * 对超链接 {@code <a>} 的处理: 过滤社交/用户 profile、导航/样板超链接及自动链接的伪域名(unwrap
     * 剥离 <a> 标签保留文本), 保留正文中的编辑性内链或作者添加的有效参考超链接。
     */
    private String cleanHtml(Element el) {
        for (Element a : el.select("a")) {
            if (shouldStripLink(a)) {
                a.unwrap();
            }
        }
        Safelist safelist = Safelist.basic();
        safelist.addAttributes("a", "target");
        // 使用 Jsoup 进行安全过滤, 清除潜在的 XSS 节点, 同时保留 basic 文本修饰与 a 链接
        return Jsoup.clean(el.html(), el.baseUri(), safelist).trim();
    }

    private boolean shouldStripLink(Element a) {
        String text = a.text().trim();
        String href = a.attr("href").trim().toLowerCase();

        // 1. 无效的 href
        if (href.isEmpty() || href.startsWith("#") || href.startsWith("javascript:")) {
            return true;
        }

        // 2. 社交/用户/分类/标签等非文章正文的导航链接
        if (href.contains("/member/") || href.contains("/user/") || href.contains("/tags/")
            || href.contains("/author/") || href.contains("/category/")
            || (href.contains("taimeiti") && href.contains("/agent/"))) {
            return true;
        }

        // 3. 用户名提及
        if (text.startsWith("@")) {
            return true;
        }

        // 4. 各种导流/样板链接文本
        String textLower = text.toLowerCase();
        if (textLower.contains("原文链接") || textLower.contains("查看原文") || textLower.contains("查看全文")
            || textLower.contains("阅读全文") || textLower.contains("下一篇") || textLower.contains("上一篇")
            || textLower.contains("延伸阅读") || textLower.contains("相关阅读") || textLower.contains("相关文章")
            || (textLower.contains("下载") && textLower.contains("app")) || textLower.contains("客户端")
            || textLower.contains("微信") || textLower.contains("微博") || textLower.contains("公众号")
            || textLower.contains("分享") || textLower.contains("前往源站")) {
            return true;
        }

        // 5. 过滤自动链接的伪域名 (如 VHv.Values.Name)
        if (looksLikeAutoLinkedJunk(text, a.attr("href"))) {
            return true;
        }

        return false;
    }

    private boolean looksLikeAutoLinkedJunk(String text, String href) {
        if (href == null || href.isEmpty()) return true;
        try {
            // 移除协议头以获取 host
            String host = href.replaceFirst("(?i)^https?://", "").replaceFirst("(?i)^www\\.", "");
            int slashIdx = host.indexOf('/');
            if (slashIdx != -1) {
                host = host.substring(0, slashIdx);
            }
            int colonIdx = host.indexOf(':');
            if (colonIdx != -1) {
                host = host.substring(0, colonIdx);
            }

            String cleanText = text.toLowerCase().replaceFirst("^www\\.", "");
            String cleanHost = host.toLowerCase();

            // 文本与 host 极其相似(作者只写了个域名, 或平台把带点的文本自动转成了链接)
            if (cleanText.equals(cleanHost) || cleanHost.startsWith(cleanText)) {
                // host 以常见域名后缀结尾则保留, 否则视为代码变量等伪域名过滤掉超链接
                String[] commonTlds = {
                    ".com", ".cn", ".net", ".org", ".io", ".me", ".cc", ".co", ".info",
                    ".edu", ".gov", ".tv", ".top", ".vip", ".xyz", ".hk", ".tw", ".jp",
                    ".us", ".uk", ".ru", ".de", ".fr", ".so", ".app", ".dev", ".icu"
                };
                for (String tld : commonTlds) {
                    if (cleanHost.endsWith(tld)) {
                        return false;
                    }
                }
                return true;
            }
        } catch (Exception e) {
            // ignore
        }
        return false;
    }

    private boolean isGenuinelyCode(Element el) {
        if (el.selectFirst("code") != null) {
            return true;
        }
        String className = el.className().toLowerCase();
        if (className.isEmpty()) {
            return true;
        }
        if (className.contains("des") || className.contains("text") || className.contains("title")
                || className.contains("summary") || className.contains("content") || className.contains("detail")
                || className.contains("article")) {
            return false;
        }
        return className.contains("code") || className.contains("highlight") || className.contains("hljs")
                || className.contains("prettyprint") || className.contains("syntax")
                || className.contains("lang-") || className.contains("language-");
    }

    private void addImage(Element img, List<ContentBlock> blocks) {
        String srcAttr = img.attr("src").trim();
        srcAttr = fixDoubleScheme(srcAttr);
        if (!srcAttr.isEmpty()) {
            img.attr("src", srcAttr);
        }

        String dataSrcAttr = img.attr("data-src").trim();
        dataSrcAttr = fixDoubleScheme(dataSrcAttr);
        if (!dataSrcAttr.isEmpty()) {
            img.attr("data-src", dataSrcAttr);
        }

        String src = "";
        if (!srcAttr.isEmpty() && !"#".equals(srcAttr)) {
            src = img.absUrl("src");
        }
        if (src.isEmpty()) {
            if (!dataSrcAttr.isEmpty() && !"#".equals(dataSrcAttr)) {
                src = img.absUrl("data-src");
            }
        }
        if (src.isEmpty() || isNoiseImage(img, src)) {
            return;
        }
        String alt = img.attr("alt").trim();
        blocks.add(new ContentBlock("image", alt.isEmpty() ? null : alt, src, null));
    }

    private String fixDoubleScheme(String url) {
        if (url == null) return "";
        url = url.trim();
        if (url.startsWith("https:https://")) {
            return url.substring(6);
        }
        if (url.startsWith("http:http://")) {
            return url.substring(5);
        }
        return url;
    }

    /**
     * 过滤噪声图片: 头像/缩略图/图标。
     * 依据 1) URL 里的小尺寸标记(如 72x72/100x100/avatar/icon);
     *      2) img 标签声明的宽高过小。
     */
    private boolean isNoiseImage(Element img, String src) {
        String lower = src.toLowerCase();
        if (lower.contains("avatar") || lower.contains("/icon") || lower.contains("logo")
                || lower.matches(".*[!/_-](\\d{1,3})x\\1[/._-].*")    // 正方形小图 NxN
                || lower.matches(".*(thumbnail|!72x72|!100x100|32x32|48x48|64x64).*")) {
            return true;
        }
        int w = parseDim(img.attr("width"));
        int h = parseDim(img.attr("height"));
        return (w > 0 && w < 120) || (h > 0 && h < 120);
    }

    private int parseDim(String s) {
        try {
            return s == null || s.isBlank() ? 0 : Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * 若祖先(在 root 范围内)是 blockquote/pre/li 等会被整体处理的容器, 则跳过, 避免重复输出。
     */
    private boolean hasProcessedAncestor(Element el, Element root) {
        Element p = el.parent();
        while (p != null && p != root) {
            String t = p.tagName();
            if ("blockquote".equals(t) || "pre".equals(t) || "li".equals(t)) {
                return true;
            }
            p = p.parent();
        }
        return false;
    }
}
