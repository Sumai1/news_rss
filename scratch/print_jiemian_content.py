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
    cursor.execute("SELECT content FROM article WHERE id = 242")
    row = cursor.fetchone()
    if row and row[0]:
        print("LENGTH OF CONTENT:", len(row[0]))
        print(row[0][:2000])
    else:
        print("Article not found or empty")
except Exception as e:
    print("Error:", e)
