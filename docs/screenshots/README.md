# 截图替换说明

README 顶部的截图预览区目前引用的是占位图（`.svg`）。把真实截图按下面的文件名放到本目录，替换后刷新仓库即可自动显示。

## 截图清单

| 文件名 | 对应页面 | 建议尺寸 |
| --- | --- | --- |
| `dashboard.png` | 今日看板（首页） | 750 × 1334（手机截图即可） |
| `chat.png` | AI 助手对话页 | 750 × 1334 |
| `trend.png` | 体重趋势页 | 750 × 1334 |

## 替换步骤

1. 在微信开发者工具里预览小程序，截取对应页面
2. 重命名为上表的文件名（如 `dashboard.png`）
3. 放到本目录 `docs/screenshots/`
4. 提交推送：
   ```bash
   git add docs/screenshots/
   git commit -m "docs: add screenshots"
   git push
   ```

> 占位用的 `.svg` 文件可保留也可删除；若删除，记得同步更新根目录 `README.md` 里的图片引用后缀为 `.png`。
