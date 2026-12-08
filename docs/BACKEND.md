# 后端：本机 llama.cpp + 双档模型

客户端只依赖 OpenAI 兼容接口，默认 `http://127.0.0.1:8080/v1`。
参考部署（Android proot Ubuntu，8 核 / 11GB）：

## 拓扑

```
App ── :8080 工具代理（dsh-tool-proxy.py）──┬─ :8081 Q3_K_M（快）
                                            └─ :8082 Q4_K_M（稳）
```

代理按请求里的 `model` 路由，同一时刻只驻留一档，切档时自动换载（约 15–20 秒）。
`GET /health` 返回 `{"status":"ok","tiers":{"q3":true,"q4":false}}`。

## 启动参数（单档示例）

```bash
llama-server \
  -m MiniCPM5-15B-A2_5B-Q3_K_M-LES.gguf \
  --no-mmap -sp --jinja -fa on --skip-chat-parsing \
  -c 16384 --parallel 1 \
  -ctk q8_0 -ctv q8_0 --cache-reuse 512 \
  -b 512 -ub 512 --moe-slot-bank 512 \
  --threads 6 --threads-batch 6 \
  --host 127.0.0.1 --port 8081
```

要点：

- `--moe-slot-bank 512` + `LLAMA_MOE_DECODE_WINDOW=auto`：预填充 6 → 16 t/s。
- `--threads 6 --threads-batch 6`，并 `taskset -c 0-5` 把两个大核留给系统。
- `-sp` 必须开：否则 `<function>` 之类 special token 会被吞，工具调用残缺。
- 不要开投机解码（DSpark 实测 0.57 t/s，负收益）。

## 实测

| 档位 | 体积 | 预填充 | 生成 |
|---|---|---|---|
| Q3_K_M-LES | 6.8 GB | 14–16 t/s | 3.9 t/s |
| Q4_K_M-LCO | 8.6 GB | 16.7 t/s | 3.1 t/s |

首轮冷启动要预填充整个系统提示+历史，约 1.4k token ≈ 100 秒；
之后同会话走前缀缓存，每轮 10–20 秒。

## 延迟预期

| 请求 | 耗时 |
|---|---|
| 空状态建议（短提示） | 15–25 s |
| 一段 200 字回答 | 60–90 s |
| 500 字长文 | 3–4 min |

这是 8 核手机跑 15B MoE 的真实速度，不是 App 的问题。
