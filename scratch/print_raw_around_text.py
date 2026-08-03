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
    cursor.execute("SELECT content FROM article WHERE id = 24")
    row = cursor.fetchone()
    if row and row[0]:
        content = row[0]
        search_str = "美国总统特朗普表示"
        idx = content.find(search_str)
        if idx != -1:
            start = max(0, idx - 200)
            end = min(len(content), idx + 300)
            print("REPR CONTEXT:")
            print(repr(content[start:end]))
            print("FULL CONTENT REPR (first 1000 chars):")
            print(repr(content[:1000]))
        else:
            print("Search text not found in HTML")
    else:
        print("Article not found or content empty")
except Exception as e:
    print("Error:", e)
