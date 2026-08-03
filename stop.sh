#!/bin/bash
# 停止所有后台运行的服务

echo "==== 正在停止 api-server 后端服务 ===="
pkill -f "api-server-1.0.0.jar"

echo "==== 正在停止 crawler 爬虫服务 ===="
pkill -f "crawler-1.0.0.jar"

echo "==== 正在停止 frontend 前端服务 ===="
pkill -f "vite"

echo "==== 所有服务已停止。 ===="
