#!/usr/bin/env bash
# 串行化的编译检查。
#
# 多个 agent 同时改安卓页面时，直接跑 ./gradlew 会抢同一把输出锁，轻则排队重则
# 报 "Could not create service ... another process"。这里用 mkdir 做一把粗锁：
# 谁拿到谁编译，其他人等。CI 与单人开发直接用 ./gradlew 即可。
set -u
cd "$(dirname "$0")"

# 这台机器环境里的 JAVA_HOME 指向一个已经删掉的路径（E:\Tools\jdk21\...），
# 不能沿用，必须硬指到 Android Studio 自带的 JDK，否则 gradle 直接起不来。
export JAVA_HOME='C:\Users\lwh\AppData\Local\Android\jdk-21.0.12.1+1'
export ANDROID_HOME='/c/Users/lwh/AppData/Local/Android/Sdk'

LOCK=".compile-agent.lock"
acquired=0
for _ in $(seq 1 240); do
  if mkdir "$LOCK" 2>/dev/null; then
    acquired=1
    trap 'rmdir "$LOCK" 2>/dev/null' EXIT
    break
  fi
  sleep 5
done
if [ "$acquired" != "1" ]; then
  echo "等待编译锁超时（20 分钟），可能有别的构建卡住了：$LOCK" >&2
  exit 3
fi

./gradlew "$@" 2>&1
