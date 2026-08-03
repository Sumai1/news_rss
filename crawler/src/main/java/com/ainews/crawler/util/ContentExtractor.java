package com.ainews.crawler.util;

import com.ainews.common.dto.ContentBlock;
import com.ainews.common.util.HtmlStructurer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 正文抽取器。
 *
 * 职责: 对摘要型 RSS(正文不在 feed 里)抓取原文网页, 用启发式规则定位正文容器;
 * 拿到正文根节点后, 委托 {@link HtmlStructurer} 完成"DOM→结构化块"的转换。
 * 结构化逻辑已下沉到 common, 供 crawler 与 api-server 复用; 本类只负责网络抓取与正文定位。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ContentExtractor {

    private final HtmlStructurer htmlStructurer;

    private static final int TIMEOUT_MS = 15_000;
    private static final String USER_AGENT =
            "Mozilla/5.0 (compatible; AiNewsBot/1.0; +https://example.com/bot)";

    /** 正文容器的候选选择器, 按优先级尝试 (越具体的选择器越靠前, 通用容器如 article/main/content 靠后) */
    private static final String[] ARTICLE_SELECTORS = {
            // 1. 快讯类与具体特定源选择器
            ".topic_content", "#j-article-content",
            ".kr-newsflash-detaile-content", ".newsflash-item", ".pre-item-des", ".item-desc",
            // 2. 文章类具体选择器
            ".caas-body", // Yahoo News body
            ".article-body", ".content-body", ".articleContent", ".article__content",
            "[itemprop=articleBody]", ".article-content", ".post-content", ".entry-content",
            ".post-entry", ".post-body", ".entry-body", ".article-item", ".article-detail",
            // 3. 通用 HTML5/ID 选择器(垫底)
            "article", "#content", "main"
    };

    public List<ContentBlock> extract(String url) {
        return extract(url, null);
    }

    /** 抓取并抽取正文为结构化块。失败返回空列表(调用方据此决定回退)。 */
    public List<ContentBlock> extract(String url, String title) {
        if (url == null || url.isBlank()) {
            return List.of();
        }

        // 1. Decode Google News URL if it is one
        if (url.contains("news.google.com")) {
            url = GoogleNewsUrlDecoder.decodeUrl(url);
        }

        try {
            Document doc = Jsoup.connect(url)
                    .userAgent(USER_AGENT)
                    .timeout(TIMEOUT_MS)
                    .followRedirects(true)
                    .get();

            if (isDataDomeOrBlocked(doc, url)) {
                throw new Exception("Blocked by bot protection (DataDome/CAPTCHA detected)");
            }

            List<ContentBlock> blocks = extractFromDoc(doc, url);
            if (!blocks.isEmpty()) {
                return blocks;
            }
        } catch (Exception e) {
            log.warn("直接抓取网页失败: {}, 原因: {}, 尝试进行标题级联检索...", url, e.getMessage());
        }

        // 2. Syndicated fallback search
        if (title != null && !title.isBlank()) {
            String syndicatedUrl = findSyndicatedUrl(title);
            if (syndicatedUrl != null && !syndicatedUrl.equals(url)) {
                log.info("查找到转载网页, 尝试抓取: {}", syndicatedUrl);
                try {
                    Document doc = Jsoup.connect(syndicatedUrl)
                            .userAgent(USER_AGENT)
                            .timeout(TIMEOUT_MS)
                            .followRedirects(true)
                            .get();
                    if (!isDataDomeOrBlocked(doc, syndicatedUrl)) {
                        List<ContentBlock> blocks = extractFromDoc(doc, syndicatedUrl);
                        if (!blocks.isEmpty()) {
                            log.info("转载网页抓取成功: {} -> {} 块", syndicatedUrl, blocks.size());
                            return blocks;
                        }
                    }
                } catch (Exception ex) {
                    log.warn("抓取转载网页失败: {}, 原因: {}", syndicatedUrl, ex.getMessage());
                }
            }
        }

        return List.of();
    }

    private List<ContentBlock> extractFromDoc(Document doc, String url) {
        try {
            Element body = findArticleRoot(doc);
            if (body == null) {
                return List.of();
            }
            List<ContentBlock> blocks = htmlStructurer.structureElement(body);
            log.info("正文抽取成功: {} -> {} 块", url, blocks.size());
            return blocks;
        } catch (Exception e) {
            log.warn("从 Document 解析正文失败: {}, 原因: {}", url, e.getMessage());
            return List.of();
        }
    }

    private boolean isDataDomeOrBlocked(Document doc, String url) {
        if (doc == null) return true;
        String html = doc.html().toLowerCase();
        String title = doc.title().toLowerCase();
        return html.contains("datadome")
                || html.contains("captcha-delivery")
                || html.contains("please enable js and disable any ad blocker")
                || title.contains("attention required")
                || title.contains("just a moment");
    }

    private String findSyndicatedUrl(String title) {
        try {
            // 1. Quoted search on yahoo.com
            String query = "site:yahoo.com \"" + title.replace("\"", "") + "\"";
            String searchUrl = "https://news.google.com/rss/search?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8) + "&hl=en-US&gl=US&ceid=US:en";
            Document searchDoc = Jsoup.connect(searchUrl).userAgent(USER_AGENT).timeout(TIMEOUT_MS).get();
            Element firstLinkEl = searchDoc.selectFirst("item > link");
            if (firstLinkEl != null) {
                return GoogleNewsUrlDecoder.decodeUrl(firstLinkEl.text());
            }

            // 2. Quoted search on msn.com
            query = "site:msn.com \"" + title.replace("\"", "") + "\"";
            searchUrl = "https://news.google.com/rss/search?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8) + "&hl=en-US&gl=US&ceid=US:en";
            searchDoc = Jsoup.connect(searchUrl).userAgent(USER_AGENT).timeout(TIMEOUT_MS).get();
            firstLinkEl = searchDoc.selectFirst("item > link");
            if (firstLinkEl != null) {
                return GoogleNewsUrlDecoder.decodeUrl(firstLinkEl.text());
            }

            // 3. Unquoted fallback on yahoo.com OR msn.com
            query = "site:yahoo.com OR site:msn.com " + title.replace("\"", "");
            searchUrl = "https://news.google.com/rss/search?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8) + "&hl=en-US&gl=US&ceid=US:en";
            searchDoc = Jsoup.connect(searchUrl).userAgent(USER_AGENT).timeout(TIMEOUT_MS).get();
            firstLinkEl = searchDoc.selectFirst("item > link");
            if (firstLinkEl != null) {
                return GoogleNewsUrlDecoder.decodeUrl(firstLinkEl.text());
            }
        } catch (Exception e) {
            log.warn("查找转载网页异常 (title: {}): {}", title, e.getMessage());
        }
        return null;
    }

    /**
     * 把已有的 HTML 片段(如全文型 RSS 的 content)直接结构化, 不发网络请求。
     * 委托 {@link HtmlStructurer}。baseUri 用于把图片相对地址转成绝对地址。
     */
    public List<ContentBlock> structureHtml(String html, String baseUri) {
        return htmlStructurer.structureHtml(html, baseUri);
    }

    /** 选出正文根节点: 优先命中选择器, 否则取文本量最大的 div */
    private Element findArticleRoot(Document doc) {
        for (String sel : ARTICLE_SELECTORS) {
            Element el = doc.selectFirst(sel);
            if (el != null) {
                // 具体选择器(非 article/main/#content): 文本超 20 字符即可, 防止短新闻/快讯因长度不足被跳过而 fallback 抓到无关内容
                int minLen = (sel.equals("article") || sel.equals("#content") || sel.equals("main")) ? 150 : 20;
                if (el.text().trim().length() > minLen || !el.select("img").isEmpty()) {
                    return el;
                }
            }
        }
        // 回退: 在所有 div 里找文本最长的
        Element best = null;
        int bestLen = 0;
        for (Element div : doc.select("div")) {
            int len = div.ownText().length() + div.select("p").text().length();
            if (len > bestLen) {
                bestLen = len;
                best = div;
            }
        }
        return bestLen > 200 ? best : doc.body();
    }
}
