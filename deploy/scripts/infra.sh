#!/usr/bin/env bash
# ============================================================
# 云枢智学 —— 开发基础设施管理脚本
# 管理 MySQL 8.0 / Redis 7 / MinIO 三个容器
#
# 用法：
#   ./scripts/infra.sh start      # 启动全部服务
#   ./scripts/infra.sh stop       # 停止（保留数据）
#   ./scripts/infra.sh restart    # 重启
#   ./scripts/infra.sh status     # 查看状态
#   ./scripts/infra.sh logs       # 跟踪日志
#   ./scripts/infra.sh reset      # 销毁容器与数据卷后重建（会丢数据）
# ============================================================
set -euo pipefail

cd "$(dirname "$0")/.."

ENV_FILE="env/.env"
ENV_EXAMPLE="env/.env.example"

# Docker CLI 路径探测
# Docker Desktop 支持两种安装位置，且不同版本/安装方式会变化：
#   - 系统级安装：C:\Program Files\Docker\Docker\resources\bin
#   - 用户级安装：%LOCALAPPDATA%\Programs\DockerDesktop\resources\bin（新版默认）
# 逐个尝试，找到即加入 PATH；若 docker 已在 PATH 中则跳过。
if ! command -v docker >/dev/null 2>&1; then
  for _dir in \
    "/c/Program Files/Docker/Docker/resources/bin" \
    "$LOCALAPPDATA/Programs/DockerDesktop/resources/bin" \
    "/c/Users/$(whoami)/AppData/Local/Programs/DockerDesktop/resources/bin"; do
    if [ -x "$_dir/docker.exe" ] || [ -x "$_dir/docker" ]; then
      export PATH="$_dir:$PATH"
      break
    fi
  done
  unset _dir
fi

# 避免 Git Bash 把容器内路径改写成 Windows 路径
export MSYS_NO_PATHCONV=1

log() { printf '\033[36m[yszx]\033[0m %s\n' "$*"; }
err() { printf '\033[31m[yszx]\033[0m %s\n' "$*" >&2; }

ensure_env() {
  if [ ! -f "$ENV_FILE" ]; then
    log "未找到 $ENV_FILE，从 $ENV_EXAMPLE 复制"
    cp "$ENV_EXAMPLE" "$ENV_FILE"
  fi
}

ensure_docker() {
  if ! docker info >/dev/null 2>&1; then
    err "Docker 未运行。请先启动 Docker Desktop。"
    exit 1
  fi
}

compose() { docker compose --env-file "$ENV_FILE" "$@"; }

case "${1:-}" in
  start)
    ensure_env; ensure_docker
    log "启动 MySQL / Redis / MinIO ..."
    compose up -d
    log "等待健康检查通过 ..."
    for i in $(seq 1 60); do
      healthy=$(compose ps --format '{{.Health}}' 2>/dev/null | grep -c healthy || true)
      if [ "$healthy" -ge 3 ]; then
        log "全部服务已就绪"
        compose ps --format 'table {{.Name}}\t{{.Status}}'
        exit 0
      fi
      sleep 2
    done
    err "等待超时，请执行 ./scripts/infra.sh logs 查看日志"
    exit 1
    ;;
  stop)
    ensure_env; ensure_docker
    log "停止服务（数据保留）"
    compose stop
    ;;
  restart)
    ensure_env; ensure_docker
    log "重启服务"
    compose restart
    ;;
  status)
    ensure_env; ensure_docker
    compose ps --format 'table {{.Name}}\t{{.Status}}\t{{.Ports}}'
    ;;
  logs)
    ensure_env; ensure_docker
    compose logs -f --tail=100
    ;;
  reset)
    ensure_env; ensure_docker
    err "警告：此操作会删除全部容器与数据卷，数据不可恢复。"
    read -r -p "确认继续？输入 yes 执行：" reply
    if [ "$reply" = "yes" ]; then
      compose down -v
      log "已清理。执行 start 重新创建。"
    else
      log "已取消"
    fi
    ;;
  *)
    # 提取文件头部注释块中的用法说明（第 5~12 行），去掉注释符号
    sed -n '5,12p' "$0" | sed 's/^# \{0,1\}//'
    exit 1
    ;;
esac