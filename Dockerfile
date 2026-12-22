# T27 部署到 Render 用。機密（MONGODB_URI、ADMIN_PASSWORD）在 Render 的環境變數設定，不寫在這裡。

# 第一階段：用 Maven 和 JDK 17 編譯，產生可執行的 jar
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
# 先只複製 pom.xml 並下載套件：之後只改程式碼時，這一層可以沿用快取
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY src/ src/
# 測試由 GitHub Actions 執行（需要 MongoDB），建置映像檔時跳過
RUN mvn -B -q package -DskipTests \
    && cp target/SecondHandBook-*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --destination extracted

# 第二階段：只帶 JRE 和程式，映像檔比較小
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --no-create-home appuser
# 套件和程式分開放，啟動比直接執行整包 jar 快
COPY --from=build /build/extracted/ ./
USER appuser
# 程式用機器的當地時間記錄和顯示時間，雲端主機預設是 UTC，要設成台灣時區
ENV TZ=Asia/Taipei
# 免費方案只有 512MB 記憶體和 0.1 顆 CPU：限制 heap，並用啟動較快、較省記憶體的 JVM 設定
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
# Render 會用 PORT 環境變數指定連接埠；沒指定時是 8080
EXPOSE 8080
CMD ["java", "-jar", "app.jar"]
