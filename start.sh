#!/bin/bash
# 启动所有服务，并使用 nohup 保证终端关闭后仍在后台运行

BASE_DIR="$( cd "$( dirname "${BASH_SOURCE[0]}" )" && pwd )"
cd "$BASE_DIR"

echo "==== 1. 启动 api-server 后端服务 (端口 8083) ===="
nohup java -Dfile.encoding=UTF-8 -jar api-server/target/api-server-1.0.0.jar > api-server.log 2>&1 &
echo "api-server 已在后台启动，日志重定向到 api-server.log"

echo "==== 2. 启动 crawler 后端爬虫 (定时执行) ===="
nohup java -Dfile.encoding=UTF-8 -jar crawler/target/crawler-1.0.0.jar > crawler.log 2>&1 &
echo "crawler 已在后台启动，日志重定向到 crawler.log"

echo "==== 3. 启动 frontend 前端服务 (端口 5173) ===="
cd "$BASE_DIR/frontend"
nohup npm run dev > ../frontend.log 2>&1 &
echo "frontend 已在后台启动，日志重定向到 frontend.log"

echo "==== 启动完成！所有服务均在后台独立运行。 ===="
