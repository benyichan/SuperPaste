# SuperPaste

全程离线的安卓剪切板文本清洗工具。粘贴文本 → 按规则清洗 → 识别手机号/邮箱/网址/数字串/日期并高亮 → 逐行复制或记录 → 本地加密记录库（标签、搜索、回收站）。

## 特性

- **全离线**：Manifest 不声明任何权限，无 INTERNET，无联网组件。
- **六阶段清洗流水线**：文本归一化 → 行级预处理 → 特殊字符清洗 → 实体识别 → 提取或分行 → 输出格式化，后者覆盖前者。
- **9 条预设规则**：统一换行、制表符处理、删零宽不可见字符、去行首尾空白、合并连续空格、数字串前后空格/引号、丢空白行、去重行，全部可开关。
- **自定义规则**：删除/替换/提取，字面或正则（自动识别正则语法），逐行/全文，可限定识别类型，三种执行时机，超时保护。
- **实体识别**：中国大陆手机号（含标准化）、邮箱、URL、连续数字串（位数可调）、五种日期；重叠取高优先级，五色高亮，可提取为独立行。
- **记录库**：Room + SQLCipher 全库加密，密钥由 Android Keystore 包裹；软删除回收站、标签、模糊搜索、分页、搜索历史。
- **清洗历史**：最近 20 条，可回填、清空。
- **备份**：JSON 导出，可选 AES-256-GCM 密码加密；合并/覆盖导入，覆盖前自动留底。
- **分享进出**：系统分享菜单、ACTION_PROCESS_TEXT 接收，结果可分享出去。
- **亚克力毛玻璃 UI**：冷灰画布 + 色雾、背景模糊玻璃卡片、胶囊按钮、悬浮底栏、实体五色高亮，支持浅色/深色主题。

## 技术栈

Kotlin 2.2.21 · Jetpack Compose（BOM 2025.12.01）· Material3 · Room 2.8.2（kapt）· DataStore · SQLCipher 4.22.0 · Haze 1.7.2 · JUnit 4

- minSdk 26 / targetSdk 36 / compileSdk 36
- 包名 `com.benyi.superpaste`

## 构建

```bash
./gradlew.bat assembleDebug      # Windows
./gradlew assembleDebug          # macOS / Linux
./gradlew.bat testDebugUnitTest  # 100 个 JVM 单测
```

Release 签名需要自行提供密钥库：在工程根目录放 `keystore.properties`：

```properties
storeFile=keystore/your-release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

`keystore/` 与 `keystore.properties` 已加入 `.gitignore`，不会提交。**请勿把签名密钥开源或提交到仓库**——任何人拿到它都能签出伪装成本应用的更新。

## 工程结构

```
app/src/main/java/com/benyi/superpaste/
  domain/        纯 Kotlin 域层：六阶段流水线、规则、识别、搜索、备份（可 JVM 单测）
  data/          Room 表/DAO/仓库、SQLCipher 加密与切换迁移、AppGraph 手工 DI
  security/      Keystore 包裹的数据库密钥、加密开关迁移
  platform/      剪切板、分享、Intent 入口
  ui/            主题、亚克力组件、四个主页 + 覆盖页
  vm/            AndroidX ViewModel
app/src/test/     100 个 JVM 单测
```

## 隐私说明

所有清洗、识别、记录、搜索都在本机完成，应用无网络权限、无联网组件。剪切板只在点「剪切板」或打开自动读取开关时读取（默认关）。日志不落任何用户内容。数据库默认整库加密，密钥由系统 Keystore 保护——换机、卸载重装、恢复出厂后旧库无法解开，长期保存请用「导出备份」。备份文件不设密码即为明文 JSON，请妥善保管。

## License

MIT，见 [LICENSE](LICENSE).
