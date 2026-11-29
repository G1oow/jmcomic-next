# v1.2.22

- 自动更新默认走 `edgeone.gh-proxy.org` 镜像，`hk.gh-proxy.org` 与 `wget.la` 作为自动备用，全部失败再回退直连
- 检查更新页新增「更新线路」选择，切换后立即生效并记住选择
- 下载落盘前校验 ZIP 魔数，镜像返回错误页时不会被当成安装包
- 移除无法直连的 `ghfast.top`（连接超时，API 代理返回 Invalid input）

# v1.2.21

- 对齐官方 APP API 版本号至 2.1.13（原内置 API 2.0.20、网络 API 1.8.2），版本号收敛为单一常量
- 内置 API 模式在创建客户端前覆盖库内版本号，首个请求即携带新版本，并继续跟随服务端 `/setting` 下发的版本
- 校准 API 线路池：剔除已失效域名，仅保留 `/setting` 返回有效 JSON 的 4 条线路（`www.cdngwc.net`、`www.cdnutc.cc`、`www.cdnutc.club`、`www.cdnhth.club`）
- 升级后自动把旧配置的线路池对齐到当前列表，已失效的选中线路回退到首选，其余配置不受影响
- 文档：修正 AGENTS.md 中本机 JDK 与 Android SDK 路径
