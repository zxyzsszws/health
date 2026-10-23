# 1) 先杀 Spring Boot 服务：按端口找 JVM，避免 mvn 父进程留下孤儿实例
for p in 8080 8081 8082 8083 8084 8085; do
  for pid in $(netstat -ano | grep -E ":$p[[:space:]].*LISTENING" | awk '{print $NF}' | sort -u); do
    taskkill //F //PID "$pid" >/dev/null 2>&1 && echo "killed $pid (port $p)"
  done
done

# 2) 再杀残留的 mvn / spring-boot:run 进程（上一步只杀了 JVM，mvn 可能还活着）
for pid in $(wmic process where "name='java.exe'" get ProcessId,CommandLine 2>/dev/null \
  | grep -iE "spring-boot:run|haiwu-" | awk '{print $NF}'); do
  taskkill //F //PID "$pid" >/dev/null 2>&1 && echo "killed mvn $pid"
done

netstat -ano | grep -E ":(8080|8081|8082|8083|8084|8085)[[:space:]].*LISTENING"   # 应无输出
