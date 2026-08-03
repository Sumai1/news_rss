import mysql.connector

try:
    conn = mysql.connector.connect(
        host="localhost",
        user="root",
        password="root123456",
        database="ai_news_db",
        port=3306
    )
    cursor = conn.cursor()
    
    # We select some articles from the database to see their content_blocks
    cursor.execute("""
        SELECT a.id, a.title, fs.source_name, a.content_blocks 
        FROM article a
        LEFT JOIN feed_source fs ON fs.id = a.source_id
        ORDER BY a.id DESC 
        LIMIT 5
    """)
    rows = cursor.fetchall()
    print(f"Fetched {len(rows)} articles:")
    for row in rows:
        aid, title, source, blocks = row
        print(f"ID: {aid} | Title: {title} | Source: {source}")
        print("Blocks:")
        print(blocks)
        print("---")
        
except Exception as e:
    print("Error:", e)
