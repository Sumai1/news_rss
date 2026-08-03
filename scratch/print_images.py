import urllib.request
from bs4 import BeautifulSoup

url = "https://36kr.com/newsflashes/3861259140764678"
req = urllib.request.Request(
    url, 
    headers={'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64)'}
)

try:
    with urllib.request.urlopen(req) as response:
        html = response.read()
    
    soup = BeautifulSoup(html, 'html.parser')
    for idx, img in enumerate(soup.find_all('img')):
        print(f"IMG {idx}:")
        print("  src:", img.get('src'))
        print("  data-src:", img.get('data-src'))
        print("  alt:", img.get('alt'))
        print("  class:", img.get('class'))
        print("  parent tag:", img.parent.name)
        print("  parent class:", img.parent.get('class'))
        print("---")
        
except Exception as e:
    print("Error:", e)
