import urllib.request
from bs4 import BeautifulSoup

url = "https://www.jiemian.com/article/14618498.html"
req = urllib.request.Request(
    url, 
    headers={'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36'}
)

try:
    with urllib.request.urlopen(req, timeout=5) as response:
        html = response.read().decode('utf-8')
    
    soup = BeautifulSoup(html, 'html.parser')
    
    # Search for "伊朗军方宣布关闭霍尔木兹海峡"
    matches = soup.find_all(string=lambda t: t and "伊朗军方宣布关闭霍尔木兹海峡" in t)
    for m in matches:
        p = m.parent
        while p and p.name != 'body':
            if p.get('class') or p.get('id'):
                print(f"Match: {repr(m.strip())} | tag: {p.name} | class: {p.get('class')} | id: {p.get('id')}")
            p = p.parent
            
except Exception as e:
    print("Error:", e)
