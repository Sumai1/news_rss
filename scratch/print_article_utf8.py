import mysql.connector
import json

try:
    conn = mysql.connector.connect(
        host="localhost",
        user="root",
        password="root123456",
        database="ai_news_db",
        port=3306
    )
    cursor = conn.cursor()
    cursor.execute("SELECT title, content, content_blocks FROM article WHERE id = 24")
    row = cursor.fetchone()
    if row:
        title, content, content_blocks = row
        with open("/root/news_rss/ai-news-platform/article_24_utf8.txt", "w", encoding="utf-8") as f:
            f.write(f"TITLE: {title}\n\n")
            f.write("--- ORIGINAL CONTENT (HTML) ---\n")
            f.write(content if content else "")
            f.write("\n\n--- PARSED BLOCKS (JSON) ---\n")
            f.write(content_blocks if content_blocks else "")
    else:
        print("Article not found")
except Exception as e:
    print("Error:", e)
