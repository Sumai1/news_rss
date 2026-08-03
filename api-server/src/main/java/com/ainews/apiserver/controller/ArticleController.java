package com.ainews.apiserver.controller;

import com.ainews.apiserver.service.ArticleFeedService;
import com.ainews.common.dto.ArticleDetailVO;
import com.ainews.common.dto.ArticleFeedVO;
import com.ainews.common.dto.Result;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 资讯流接口。
 */
@RestController
@RequestMapping("/api/v1/articles")
@RequiredArgsConstructor
public class ArticleController {

    private final ArticleFeedService articleFeedService;

    /**
     * GET /api/v1/articles?page=1&size=10&category=xxx
     * 按发布时间倒序的主文章资讯流, 含分类过滤。
     */
    @GetMapping
    public Result<Map<String, Object>> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String category) {

        if (page < 1) {
            page = 1;
        }
        if (size < 1 || size > 50) {
            size = 10;
        }

        IPage<ArticleFeedVO> result = articleFeedService.getFeed(page, size, category);

        Map<String, Object> body = new HashMap<>();
        body.put("list", result.getRecords());
        body.put("total", result.getTotal());
        body.put("page", result.getCurrent());
        body.put("size", result.getSize());
        body.put("pages", result.getPages());
        return Result.ok(body);
    }

    /**
     * GET /api/v1/articles/categories
     * 查询所有可用的分类列表。
     */
    @GetMapping("/categories")
    public Result<List<String>> categories() {
        return Result.ok(articleFeedService.getCategories());
    }

    /**
     * GET /api/v1/articles/{id}
     * 文章详情(站内展示): 正文。
     */
    @GetMapping("/{id}")
    public Result<ArticleDetailVO> detail(@PathVariable Long id) {
        ArticleDetailVO detail = articleFeedService.getDetail(id);
        if (detail == null) {
            return Result.error(404, "文章不存在");
        }
        return Result.ok(detail);
    }

    /**
     * 图片代理允许的源站白名单(及其子域)。
     * 前端仅对这几个有防盗链的源走代理, 其余图片直连加载。
     */
    private static final java.util.Set<String> IMG_PROXY_ALLOWED_HOSTS = java.util.Set.of(
            "sspai.com", "zbstatic5.com", "zaobao.com");

    /**
     * GET /api/v1/articles/image-proxy?url=xxx
     * 代理图片以绕过防盗链限制。
     *
     * 安全约束(防 SSRF):
     *  - 仅允许 http/https;
     *  - 仅允许白名单源站(及其子域);
     *  - 拒绝解析到内网/环回/链路本地地址的主机;
     *  - 禁止跟随重定向(防止重定向到内网绕过校验);
     *  - 仅回写 image/* 内容。
     */
    @GetMapping("/image-proxy")
    public void proxyImage(
            @RequestParam String url,
            jakarta.servlet.http.HttpServletResponse response) {
        java.net.HttpURLConnection conn = null;
        try {
            java.net.URI uri = java.net.URI.create(url);
            String scheme = uri.getScheme();
            String host = uri.getHost();

            if (scheme == null
                    || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    || host == null
                    || !isImageHostAllowed(host)
                    || resolvesToInternalAddress(host)) {
                response.sendError(400, "Invalid or disallowed image URL");
                return;
            }

            conn = (java.net.HttpURLConnection) uri.toURL().openConnection();
            conn.setInstanceFollowRedirects(false);

            String lowerHost = host.toLowerCase();
            if (lowerHost.endsWith("sspai.com")) {
                conn.setRequestProperty("Referer", "https://sspai.com/");
            } else if (lowerHost.endsWith("zbstatic5.com") || lowerHost.endsWith("zaobao.com")) {
                conn.setRequestProperty("Referer", "https://www.zaobao.com/");
            }
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(15000);

            int responseCode = conn.getResponseCode();
            if (responseCode >= 400) {
                response.sendError(responseCode, "Proxy failed to fetch image");
                return;
            }

            String contentType = conn.getContentType();
            if (contentType == null || !contentType.toLowerCase().startsWith("image/")) {
                response.sendError(415, "Not an image resource");
                return;
            }

            response.setContentType(contentType);
            response.setContentLength(conn.getContentLength());

            try (java.io.InputStream in = conn.getInputStream();
                 java.io.OutputStream out = response.getOutputStream()) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = in.read(buffer)) != -1) {
                    out.write(buffer, 0, bytesRead);
                }
                out.flush();
            }
        } catch (Exception e) {
            try {
                response.sendError(500, "Image proxy error");
            } catch (Exception ignored) {}
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /** 主机是否属于图片代理白名单(精确匹配或子域)。 */
    private boolean isImageHostAllowed(String host) {
        String h = host.toLowerCase();
        for (String allowed : IMG_PROXY_ALLOWED_HOSTS) {
            if (h.equals(allowed) || h.endsWith("." + allowed)) {
                return true;
            }
        }
        return false;
    }

    /** 主机是否解析到内网/环回/链路本地等不可对外暴露的地址。无法解析也视为不安全。 */
    private boolean resolvesToInternalAddress(String host) {
        try {
            for (java.net.InetAddress addr : java.net.InetAddress.getAllByName(host)) {
                if (addr.isAnyLocalAddress() || addr.isLoopbackAddress()
                        || addr.isLinkLocalAddress() || addr.isSiteLocalAddress()
                        || addr.isMulticastAddress()) {
                    return true;
                }
            }
            return false;
        } catch (java.net.UnknownHostException e) {
            return true;
        }
    }
}
