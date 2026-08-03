package com.ainews.crawler.util;

import com.rometools.rome.feed.synd.SyndContent;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.HttpURLConnection;
import java.net.URI;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * RSS / Atom 解析工具。基于 ROME。
 */
@Slf4j
@Component
public class RssParser {

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 30_000;
    private static final String USER_AGENT =
            "Mozilla/5.0 (compatible; AiNewsBot/1.0; +https://example.com/bot)";

    /**
     * 解析一个 RSS 链接, 返回文章列表。
     * 任何网络/解析异常都会被捕获并返回空列表, 不影响其它源的抓取。
     */
    public List<RssItem> parse(String rssUrl) {
        List<RssItem> result = new ArrayList<>();
        HttpURLConnection conn = null;
        try {
            URI uri = URI.create(rssUrl);
            conn = (HttpURLConnection) uri.toURL().openConnection();
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);

            SyndFeedInput input = new SyndFeedInput();
            try (XmlReader reader = new XmlReader(conn)) {
                SyndFeed feed = input.build(reader);
                for (SyndEntry entry : feed.getEntries()) {
                    RssItem item = toItem(entry);
                    if (item != null) {
                        result.add(item);
                    }
                }
            }
            log.info("解析 RSS 成功: {} -> {} 条", rssUrl, result.size());
        } catch (Exception e) {
            log.error("解析 RSS 失败: {}, 原因: {}", rssUrl, e.getMessage());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return result;
    }

    private RssItem toItem(SyndEntry entry) {
        String link = entry.getLink();
        if (link == null || link.isBlank()) {
            link = entry.getUri();
        }
        String title = entry.getTitle();
        if (link == null || link.isBlank() || title == null || title.isBlank()) {
            return null;
        }
        return new RssItem(
                title.trim(),
                link.trim(),
                extractContent(entry),
                extractPublishTime(entry));
    }

    /** 优先取 content, 其次 description */
    private String extractContent(SyndEntry entry) {
        if (entry.getContents() != null && !entry.getContents().isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (SyndContent c : entry.getContents()) {
                if (c.getValue() != null) {
                    sb.append(c.getValue());
                }
            }
            if (!sb.isEmpty()) {
                return sb.toString();
            }
        }
        if (entry.getDescription() != null && entry.getDescription().getValue() != null) {
            return entry.getDescription().getValue();
        }
        return "";
    }

    private LocalDateTime extractPublishTime(SyndEntry entry) {
        Date date = entry.getPublishedDate() != null
                ? entry.getPublishedDate()
                : entry.getUpdatedDate();
        if (date == null) {
            return LocalDateTime.now();
        }
        LocalDateTime pubTime = LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
        
        // 兜底防御逻辑：如果解析出的发布时间处于未来，说明 RSS 源很可能存在时区标记错误（例如中国媒体把北京时间标记为 GMT 导致多出 8 小时）
        LocalDateTime now = LocalDateTime.now();
        if (pubTime.isAfter(now)) {
            LocalDateTime adjusted = pubTime.minusHours(8);
            if (!adjusted.isAfter(now)) {
                pubTime = adjusted;
            } else {
                pubTime = now; // 如果减去 8 小时后依然在未来，以当前系统时间为准，防止页面显示未来文章
            }
        }
        return pubTime;
    }

    /**
     * RSS 单条文章。
     */
    public record RssItem(String title, String link, String content, LocalDateTime publishTime) {
    }
}
