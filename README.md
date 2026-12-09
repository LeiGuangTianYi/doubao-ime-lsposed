# 豆包输入法 · 上滑符号模块（LSPosed）v0.4

![模块界面](images/screenshot-v0.4.png)

给「豆包输入法」(`com.bytedance.android.doubaoime`) 的 LSPosed 模块：26 字母键**上滑**输入一个可自定义的符号，松手才上屏（上滑过程中在键盘上方显示符号气泡）。

已在 **豆包输入法 1.5.4 / Android 15 / LSPosed 2.1.1** 真机验证。

## v0.4 更新

- **气泡停留时长可调**：默认 `120ms`（比上版的 600ms 短很多）；模块 App 里有 0–1000ms 滑杆，`0` = 松手立即消失。
- **中文 / 英文分开的两套默认表**：中文键盘默认全角符号（`１～！＠…`），英文键盘默认半角 ASCII（`1~!@…`）；App 里分「中文符号（全角）」「英文符号（半角）」两个标签页，可以分别自定义。
- **署名**：模块 App 与模块描述中显示「作者：雷光天翼」。
- 旧版 v0.3 的单套配置（v1 JSON）会自动迁移到英文表，中文表继续使用全角默认，避免升级后中文变半角。

## 功能

- 26 字母键上滑 → 显示符号气泡 → 松手把符号提交到输入框（不再把字母提交上去）。
- 默认映射（搜狗风格，中文全角）：

  | 字母 | Q | W | E | R | T | Y | U | I | O | P |
  |---|---|---|---|---|---|---|---|---|---|---|
  | 符号 | １ | ２ | ３ | ４ | ５ | ６ | ７ | ８ | ９ | ０ |

  | 字母 | A | S | D | F | G | H | J | K | L |
  |---|---|---|---|---|---|---|---|---|---|
  | 符号 | ～ | ！ | ＠ | ＃ | ％ | ＂ | ＇ | ＊ | ？ |

  | 字母 | Z | X | C | V | B | N | M |
  |---|---|---|---|---|---|---|---|
  | 符号 | （ | ） | － | ＋ | ＝ | ／ | 、 |

  英文键盘默认是同一张表的 ASCII 半角版（`Q→1`、`A→~`、`M→\`），两者可各自改。

- 模块 App 里点任意字母键，可把符号改成任意字符串（支持多字符），可一键「恢复当前语言默认」或「恢复中英文全部默认」，配置实时生效（广播推送，最多几秒刷新角标）。
- 键帽右上角会同步显示当前配置的符号（原生角标由 native 绘制，模块关闭自带上滑后原生角标不再显示，因此由模块自绘覆盖）。
- 中文 / 英文 26 键布局均生效；普通点击、长按、候选、删除等原有行为不受影响。

## 安装 / 启用

1. 安装 [`apk/豆包输入法上滑符号-v0.4.apk`](apk/豆包输入法上滑符号-v0.4.apk)（包名 `com.lead.doubaoswipe`）。
2. 打开 LSPosed 管理器 → 模块 → 启用「豆包上滑符号」。
3. 作用域勾选「豆包输入法」（`com.bytedance.android.doubaoime`）。
4. 强制停止一次豆包输入法（或重启手机）后生效。

打开模块 App 即可修改映射；保存后立即推送到输入法进程，重新弹出的键盘角标会同步更新。

## 技术要点（便于后续维护/适配新版本）

- 入口 `assets/xposed_init` → `com.lead.doubaoswipe.ModuleHook`，在 `handleLoadPackage` 直接装钩子（不依赖 Application 上下文）。
- `KeyboardView.onTouchEvent`：DOWN 原样放行；MOVE 竖向越过阈值（约 36dp）时构造一个 `ACTION_CANCEL` 注入原方法，让 native 放弃这次按键；随后 MOVE 只更新气泡；UP 时调 `KeyboardJni.commitSymbol(symbol, true)` 并隐藏气泡。
- 中/英判断：hook 内反射调用 `ya.a.f()`（返回 `KeyboardInputMode`：PY26/ENGLISH26/PY9/…），结果缓存 300ms；仅 26 键布局接管，其它布局不接管也不画角标。
- 气泡：静态方法 `KeyboardView.showFusiyinSingleBubble(String, int, int)` / `hideFusiyinSingleBubble()`，坐标为 KeyboardView 局部坐标；模块对左右边界做了 clamp；停留时长来自配置 `bubbleMs`。
- 键位识别：`keyAt()` 用 view 宽高 + 底部锚定换算（常量为标准 26 键几何：`BASE_W=1080, BASE_H=791, PITCH=106.4, ROW1_X0=60.5, ROW2_X0=114, ROW3_X0=220.5, ROW3_LEFT=170, ROW3_RIGHT=912`，行顶/行底见 `ModuleHook.ROW*_Y`）。
- 配置传递：模块 App 把配置序列化成 v2 JSON（`{"v":2,"bubbleMs":120,"zh":{…},"en":{…}}`），用广播 `com.lead.doubaoswipe.CONFIG`（`setPackage("com.bytedance.android.doubaoime")`）推送；输入法进程里注册的接收器写入豆包自己的 SharedPreferences（`doubaoswipe`/`map`）。原因：OPPO 的应用数据隔离导致模块 App 的私有目录连 root 都读不到，`XSharedPreferences`/ContentProvider 在豆包进程里都取不到数据。
- 角标绘制：hook `KeyboardView.onDraw(Canvas)` 的 after 回调，`KeyHintsOverlay.draw()` 直接画文字，避免插子 View 时的布局时序问题。
- 原生「上滑输入数字符号」开关（`enable_key_fusiyin`）会被模块强制置为 false（写 pref + `KeyboardJni.updateSettingsBooleanValue` 推给引擎），否则自带上滑会与本模块手势冲突。

## 构建

```
cd module
JAVA_HOME=D:\apkbuild\jdk17\jdk-17.0.20+8
D:\apkbuild\gradle\gradle-8.5\bin\gradle.bat assembleDebug --offline
```

产物：`module/app/build/outputs/apk/debug/app-debug.apk`。

## 兼容性与限制

- 只处理标准 26 键（中/英文）布局；九键、手写、符号页、工具栏等布局不处理（高度/键位不匹配时不会画角标）。
- 依赖豆包 1.5.4 的类名/方法名（`KeyboardView`、`KeyboardJni`、`ya.a`）；豆包升级后若这些符号变化，需要重新适配。
- 模块内会关闭豆包的「上滑输入数字符号」；在豆包设置里重新打开也会被模块强制关闭（避免双重输入）。
- 键帽角标是模块自绘（颜色 `0xC8B6BEC6`、字号 24×缩放、右上角偏移 38/34×缩放），想调整见 `KeyHintsOverlay.java`。
- 测试期间在备忘录里新建过测试笔记（2026/12/09 02:33 左右，16 字），如不需要可手动删除；被测试改动过的「相机配置」笔记已通过撤销恢复到原内容（190 字）。

## 验证记录（v0.4 真机，2026-12-09）

- LSPosed 日志：`hooked KeyboardView.onTouchEvent` / `hooked KeyboardView.onDraw` / `hooked ImeService.onCreate` / `loaded in process=com.bytedance.android.doubaoime`。
- 中文 26 键：上滑 Q → `mode=PY26 key=Q sym=１` → `commitSymbol(１, true) ok`；搜索框实际文本含 `U+FF11`（全角 １）。
- 英文 26 键：上滑 L → `mode=ENGLISH26 sym=?` → `commitSymbol(?, true) ok`；实际文本 `U+003F`（半角 ?）；上滑 Q → `U+0031`（半角 1）。
- 自定义：App 里把中文 Q 设为 `18` 后，上滑 Q 提交 `18`；再点「恢复中英文全部默认」，中文 Q 回到 `１`。
- 模块 App：作者行「作者：雷光天翼」、气泡滑杆 120 ms、中文/英文两套网格均在真机截图确认。
