# 云笺 Paperlark 前端

从 `frontend/` 启动。统一使用 npm，依赖版本由 `package-lock.json` 固定。

```powershell
npm.cmd ci
npm.cmd run dev
```

开发服务器默认连接 http://127.0.0.1:8080 的 Spring Boot。演示时在 .env.local 中设置 VITE_USE_MOCK=true 并重启，打开本地地址即可进入演示论文库。下载下方的示例 PDF 后，可打开 **Attention Is All You Need**，点击 **生成概览**，再点引用验证 PDF 第 2 页定位。概览使用预先整理的内容，真实问答依赖后端解析、索引及会话服务。演示的上传、对话和笔记保留在当前页面内存中。最近阅读按当前浏览器和账号记录，首次打开演示账号时预览三篇论文。

### 演示论文来源

将下列原版 PDF 存入 `src/mock/papers/`，文件名使用链接后的 arXiv 版本号。此目录仅用于本地开发，排除在 Git 和生产构建之外。

| 论文 | 原版 PDF | 本地文件名 |
| --- | --- | --- |
| InstructGPT | [arXiv](https://arxiv.org/pdf/2203.02155v1) | `2203.02155v1.pdf` |
| Self-Instruct | [arXiv](https://arxiv.org/pdf/2212.10560v1) | `2212.10560v1.pdf` |
| DPO | [arXiv](https://arxiv.org/pdf/2305.18290v1) | `2305.18290v1.pdf` |
| DeepSeekMath | [arXiv](https://arxiv.org/pdf/2402.03300v1) | `2402.03300v1.pdf` |
| DeepSeek-R1 | [arXiv](https://arxiv.org/pdf/2501.12948v1) | `2501.12948v1.pdf` |
| Attention Is All You Need | [arXiv](https://arxiv.org/pdf/1706.03762v1) | `1706.03762v1.pdf` |

## 连接 Spring Boot

复制 `.env.example` 为 `.env.local`，保留 `VITE_USE_MOCK=false`，并将 `PAPER_READER_API_TARGET` 指向后端地址。重启开发服务器后，`/api/v1` 由 Vite 代理到后端。

```powershell
npm.cmd run build
```

静态构建产物位于 `dist/`，使用真实接口。部署时应将前端路由回退到 `index.html`，将同源 `/api/v1` 转发给 Spring Boot。构建和开发启动会从锁定的 PDF.js 包复制阅读器运行所需的字体、字符映射和 WASM 资源。

[统一接口文档](../docs/02_统一接口文档.md)
