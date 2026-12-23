# 海大二手書交易平台

國立臺灣海洋大學 115 學年度軟體工程期末專題（第六組），題目 G「二手書交易平台」。海大學生可以用學校 Email 註冊，刊登、尋找和購買二手課本，並在平台內約定交付。

本專案以課程提供的 BookReview 範例（Spring Boot + MongoDB）為基礎架構改寫。

## 期末報告

**[開啟期末報告投影片](https://claude.ai/artifact/B2Sn3dPt2m6NrBh8EJ3i74)**（用電腦瀏覽器開啟，按 → 換頁）

## 線上系統

**https://ntou-secondhandbook.onrender.com**

- 使用免費方案，15 分鐘沒有人使用就會休眠。休眠後第一次打開要等大約 1 分鐘，之後就會恢復正常速度。
- 至少開放到 2027-01-18。
- 註冊只收 `@mail.ntou.edu.tw` 的 Email，系統不會寄驗證信。
- 建議用電腦瀏覽器操作。手機可以使用，但部分版面會超出螢幕（見「已知限制」）。

## 文件、看板與影片

| 項目 | 網址 | repo 內的存檔 |
|---|---|---|
| 需求文件 0.5 | [HackMD](https://hackmd.io/@JG5S7CRvTyC3YMMPTVlj2A/r1RLAnxqze) | `docs/iteration3/需求文件.md`、`需求文件.pdf` |
| 設計文件 0.4 | [HackMD](https://hackmd.io/8I284acdS_-CJk8TuII-mQ) | `docs/iteration3/設計文件.md`、`設計文件.pdf` |
| 測試文件 0.6 | [HackMD](https://hackmd.io/CHR_FMERRZ-9vpbDO9jVRw) | `docs/iteration3/測試文件.md`、`測試文件.pdf` |
| 使用者故事地圖 | [Miro](https://miro.com/app/board/uXjVEcYsoOo=/?share_link_id=915811621196) | `docs/lab1/`（Lab 1 版本） |
| 專案看板 | [Trello](https://trello.com/b/hiVszH61) | — |
| 影片 | [Iteration 1](https://youtu.be/OoV9Ew2TyBw)、[Iteration 2](https://youtu.be/p9iTYCeeC3M)、[Iteration 3](https://youtu.be/dFp1bVJ-kE0) | — |

`docs/iteration1/`、`docs/iteration2/` 是前兩次繳交的存檔。環境安裝提示在 `docs/環境安裝.md`。

## 功能清單

| 故事 | 內容 | 完成於 |
|---|---|---|
| US01 註冊帳號 | 學校 Email 註冊、登入、登出 | Iteration 2 |
| US02 刊登書籍 | 書名、作者、版次、科目、書況等級、售價、交付方式與照片；前後端都檢查 | Iteration 1，Iteration 3 加版次 |
| US03 尋找書籍 | 書名搜尋、科目與書況篩選、三種排序 | Iteration 1 |
| US04 送出訂單 | 購物車依賣家分組，選面交或寄送，運費一筆訂單只收一次 | Iteration 2 |
| US05 處理訂單 | 賣家接受或拒絕；接受後自動拒絕同一本書的其他訂單 | Iteration 2 |
| US06 協調交付 | 訂單內的買賣雙方訊息、未讀數 | Iteration 3 |
| US07 審核書籍 | 管理員核准或退回，退回要寫原因 | Iteration 2 |
| US08 處理違規帳號 | 管理員停用和恢復帳號，已登入的人也會立刻失效 | Iteration 3 |
| US09 了解書籍資訊 | 書籍詳細頁、其他賣家的同一本書 | Iteration 3 |
| US10 下架書籍 | 下架、修改後重新送審 | Iteration 3 |
| US11 確認收書 | 買家確認收到後才成交；超過 7 天未確認時提醒雙方 | Iteration 2，Iteration 3 加提醒 |
| US12 評價賣家 | 完成訂單後評分，詳細頁顯示賣家的評價統計 | Iteration 3 |
| US13 查看統計 | 管理員查看書籍、訂單和帳號的數量 | Iteration 3 |
| US14 熱門推薦 | 列出最近 30 天最常被下單的書 | Iteration 3 |

## 品質提升措施

| 措施 | 做法與結果 |
|---|---|
| 自動測試 | 本機 `./mvnw test` 共 269 個：262 個通過、0 個失敗、7 個略過。略過的是要用 replica set 的 Transaction 測試，已在臨時 replica set 另外執行，45 次全部通過 |
| 系統測試 | 80 個案例，用腳本操作真正的 Chrome。第一次 79 個通過，修正問題後重測，80 個通過 |
| 測試覆蓋率 | JaCoCo 量測後端：行 95.9%、分支 92.0%。不含前端 JavaScript |
| 確認測試有效 | 故意改壞 8 條重要規則，8 條都有自動測試失敗 |
| 持續整合 | GitHub Actions 在每次 push 用 replica set 版的 MongoDB 執行全部測試（`.github/workflows/test.yml`），307 個全部通過、0 個略過（[執行紀錄](https://github.com/leahcimm/SecondHandBook/actions/runs/51073507166)） |
| 避免重複成交 | 改書籍和訂單狀態時用條件更新：資料庫裡還是原本的狀態才改。兩筆訂單同時接受時，只有一筆成功 |
| 資料一致 | 接受、取消、確認收到各包成一個 MongoDB Transaction，中途失敗會全部復原。線上版已開啟 |
| 權限檢查 | 每個操作都在後端檢查身分，不只靠畫面隱藏按鈕。沒登入回 401，沒有權限回 403 |
| 帳號與輸入安全 | 密碼用 BCrypt 雜湊；使用者輸入的文字顯示時跳脫 HTML；密碼和連線字串只放環境變數，不進 git |
| 效能 | 本機 500 本書的列表，95% 在 1.27 秒內顯示完成；刊登附 5MB 照片的書，95% 在 0.6 秒內完成 |

GitHub Actions 的數字比本機多，是因為它有 replica set，會執行 Transaction 測試，其中兩個方法各重複 20 次。完整的測試方法、結果和限制見 `docs/iteration3/測試文件.md`。

## AI 協作方式

Iteration 3 由組長使用 Claude Code（AI 工具）協助寫程式、測試和文件。需求和技術決定由組長做，AI 提出方案並實作。

### 協作流程與迭代機制

1. **先寫計畫**：SPEC 寫要做什麼，PLAN 寫怎麼做，再拆成一張一張的工作單。
2. **一個 AI session 只做一張工作單**：範圍小，AI 不用讀整個專案，也比較容易檢查。
3. **寫交接紀錄**：每張工作單結束時，寫下做法、測試結果、已知限制，以及文件哪裡要改。下一個 session 讀交接紀錄接手。
4. **每個段落都 commit**：訊息開頭是工作單編號，例如 `T14＋T18`，可以從 commit 找到對應的工作。
5. **計畫有變就先改計畫**：AI 發現計畫要改時先停下來詢問，組長同意後才改。

### 規格與限制的設定

- **開工規則**：只做這張工作單的範圍；發現其他問題先記下，不順手改；改需求或技術決定要先問；不能自己 push。
- **驗收標準**：每張工作單都有「做完的標準」，AI 收工前要逐條檢查。例如「兩筆訂單同時接受，只有一筆成功，另一筆回 400」。
- **測試環境分開**：實測用另外的資料庫和連接埠，不碰平常使用的資料。
- **誠實原則**：沒過就寫沒過，沒測就寫沒測。
- **機密**：密碼和連線字串由組長自己填，不交給 AI。

### AI 產出的驗證方式

AI 寫的測試全部通過，只代表程式和測試一致，所以另外做了這些檢查：

- 預期結果依需求文件訂定，不從程式反推。
- 同一個案例除了自動測試，也在真正的瀏覽器和資料庫上執行。
- 故意改壞 8 條規則，確認測試會失敗。
- 組長抽查三個重要案例（運費只收一次、自動拒絕其他買家、確認收到）：先對照需求確認預期結果正確，再親自在瀏覽器操作，結果一致。
- 前端先做示範頁，組長選定方向後才套用到所有頁面。

### 依驗證結果修正的例子

| 驗證時發現 | 修正 | commit |
|---|---|---|
| 效能量測時，500 本書的列表 95% 要 2.37～2.91 秒，超過 2 秒的目標。原因是 AI 加的進場動畫太長 | 動畫由 1.1 秒縮短成 0.4 秒，重測為 1.27 秒 | `d486c17` |
| 按「確認收到」會直接完成訂單，按錯不能復原 | 加上確認視窗 | `d486c17` |
| 同一位賣家在兩個分頁同時接受同一本書的兩筆訂單，兩筆都可能成功 | 改用條件更新並加上 Transaction，50 輪測試都只成交一筆 | `8a9fe71` |
| 核准書籍時會寫回整份資料，可能蓋掉賣家同時做的修改 | 只更新審核相關的欄位 | `bfa6395` |
| 測試沒有檢查書的狀態有沒有存回資料庫，漏存也會通過 | 補上檢查 | `8d082b6` |
| 部署後，畫面上的時間慢 8 小時 | 部署環境改用台灣時區 | `f357ee3` |

## 系統展示後的改善項目

### Iteration 1 Review

| 意見 | 改善 |
|---|---|
| 書況沒有標準 | 書況改成五個等級，刊登時必選，可以依書況篩選 |
| 運費如何處理 | 預設校內面交，賣家可以另外提供寄送並填運費；一筆訂單只收一次，取最高的一筆 |
| 多位賣家賣同一本書 | 列表預設依價格排序；詳細頁列出其他賣家的同一本書（Iteration 3） |
| 交易如何確認 | 買家按「確認收到」才算成交（Iteration 2）；超過 7 天未確認時提醒雙方（Iteration 3） |

### Iteration 2 Review

| 意見 | 改善（Iteration 3） |
|---|---|
| 助教：接受訂單有三個步驟，中途出錯怎麼辦？有沒有用 Transaction？ | 接受、取消、確認收到都包成 Transaction；用測試讓資料庫在中途拒絕寫入，確認書和訂單都回到原狀 |
| 老師：教科書的作者和版本很重要 | 作者改成必填，新增版次；書名、作者、版次都相同才算同一本書 |
| 老師：書況由賣家自己說，沒有人審核 | 買家收到書後，可以評價書況是否和描述相符；詳細頁顯示賣家的相符比例。書況仍由賣家自評 |
| 老師：元件圖的「目前使用者」顆粒太細，不像 Component | 從元件圖移除，改放在類別圖的 `CurrentUser` |
| 同學：能不能在平台上直接和賣家對話？ | 新增訂單內的訊息功能，並提醒「請勿在收到書之前先付款」 |

另外也重做了所有頁面的外觀，並把系統部署到線上。

## 已知限制

- **手機版面只有部分達成（NFR-05）**：黃宇廷用手機操作過，可以使用。375px 寬度下仍有問題：首頁超出螢幕、登入後導覽列的登出鍵被切掉、書籍列表太擠。1920px 的電腦寬度沒有發現超出畫面的內容。
- 不提供線上金流，付款由買賣雙方自行協調。
- 不會寄 Email，也不驗證註冊的 Email 是不是本人的；訂單提醒和未讀訊息要打開網站才看得到。
- 訊息每 5 秒更新一次，不是即時推播。
- 購物車存在瀏覽器，換電腦或換瀏覽器看不到原本的購物車。
- 50 人同時使用時，只量過伺服器的回應時間，沒有量瀏覽器顯示完成的時間。效能都在本機量測，沒有量線上版。
- 登入狀態存在伺服器記憶體，服務休眠或重新部署後要重新登入。
- 黑名單和書籍交換沒有實作，列為未來規劃。

各功能較細的限制見 `docs/iteration3/設計文件.md` 第 9 章。

## 技術

- 後端：Java 17、Spring Boot 3.3、Spring Security、Spring Data MongoDB
- 前端：HTML、CSS、JavaScript、Bootstrap 5；首頁、登入、註冊的 3D 背景用 Three.js
- 資料庫：MongoDB，書籍照片也存在資料庫（GridFS）
- 測試：JUnit 5、Mockito、Spring Security Test、JaCoCo
- 部署：Render（Docker）和 MongoDB Atlas

## 在自己電腦上執行

1. 安裝 JDK 17 以上與 MongoDB Community Server，並確認 MongoDB 正在執行。
   - Mac（Homebrew）：`brew services start mongodb-community`
   - Windows：安裝時勾選「Install MongoDB as a Service」即會自動執行。
2. 下載專案：`git clone https://github.com/leahcimm/SecondHandBook.git`
3. 在專案資料夾執行：
   - Mac：`chmod +x mvnw`（第一次）然後 `./mvnw spring-boot:run`
   - Windows：`mvnw.cmd spring-boot:run`
4. 看到 `Started SecondHandBookApplication` 後，打開 http://localhost:8080

執行測試：`./mvnw test`。測試需要本機的 MongoDB，覆蓋率報告在 `target/site/jacoco/`。

## 部署

程式部署在 Render（Docker，`Dockerfile`），資料庫和書籍照片放在 MongoDB Atlas。機密只設定在 Render 的環境變數，不寫進 repo。

| 環境變數 | 本機預設 | 線上 |
|---|---|---|
| `MONGODB_URI` | `mongodb://localhost:27017` | Atlas 連線字串（機密） |
| `MONGODB_TRANSACTIONS` | `false` | `true`（需要 replica set） |
| `ADMIN_PASSWORD` | 本機展示用密碼 | 自訂密碼（機密） |
| `ADMIN_SHOW_ON_LOGIN` | `true` | `false` |
| `MONGODB_DATABASE`、`ADMIN_EMAIL` | 見 `application.properties` | 不用設，和本機相同 |
| `PORT` | `8080` | Render 自動提供 |

push 到 `main` 後不會自動更新線上版，要在 Render 按 **Manual Deploy → Deploy latest commit**。

## 專案結構

```
src/main/java/ntou/cs/secondhandbook/
├── controller/   接收 /api/** 請求，另有 /uploads/** 提供照片
├── service/      商業規則：書籍、訂單、訊息、評價、帳號、統計、照片儲存
├── repository/   資料庫存取，包含改狀態用的條件更新
├── model/        資料類別和表單
├── config/       登入與權限、停用帳號檢查、Transaction 開關、建立管理員帳號
└── exception/    錯誤處理，統一回傳中文訊息
src/main/resources/
├── static/       各頁面的 HTML、css/site.css、js/common.js、js/scene.js
└── application.properties
src/test/         自動測試
```

API 清單、資料欄位和類別圖見 `docs/iteration3/設計文件.md`。

## 組員與貢獻

| 學號 | 姓名 |
|---|---|
| 01157009 | 黃宇廷（組長） |
| 01257129 | 吳紀潓 |
| 01357006 | 李宥勳 |
| 01357136 | 楊孟芸 |

- US09 書籍詳細頁和 US10 下架參考楊孟芸的分支 `SecondHand`（commit `55144bc`），再改接現在的登入和訂單流程。
- Iteration 3 的開發、測試和部署由黃宇廷使用 Claude Code 進行。
- 各項工作的負責人見 Trello 看板。
