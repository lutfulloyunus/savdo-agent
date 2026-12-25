# savdo-agent

[![tests](https://github.com/lutfulloyunus/savdo-agent/actions/workflows/test.yml/badge.svg)](https://github.com/lutfulloyunus/savdo-agent/actions/workflows/test.yml)

A Telegram AI assistant for shop owners. Ask about sales and stock in plain language, and a lead agent splits the question between a sales agent and an inventory agent that query the database.

- **Multi-agent tool use** with the Claude API and the official Java SDK
- **Numbers come from SQL**, through a fixed set of tools
- **Human approval**: the agent can only draft a purchase, a person confirms it
- **Daily report** to Telegram through n8n

Java 21 · Claude API · H2 · Telegram Bot API · n8n · Docker

---

## O'zbekcha

Do'kon egasi uchun Telegram AI yordamchi: savdo va ombor haqida oddiy tilda so'raysiz, agentlar bazadan javob topadi.

- **Bosh agent** savolni bo'lib, **savdo** va **ombor** agentlariga beradi, javoblarini birlashtiradi.
- Raqamlar faqat SQL so'rovlaridan olinadi, AI ularni o'zidan to'qimaydi.
- Agent faqat xarid **qoralamasini** yaratadi. Tasdiqlashni faqat odam `/tasdiq <id>` bilan qiladi.
- **Kunlik hisobot** n8n orqali har kuni 09:00 da Telegram'ga keladi.

Texnologiyalar: Java 21, Claude API (rasmiy `anthropic-java` SDK, tool use), H2, Telegram Bot API, n8n.

```
Telegram ──► TelegramBot ──► BotCommands ──┬─ /tasdiq, /qoralamalar, /hisobot  (odam, AI'siz)
                                           └─ matn ──► Team (bosh agent)
                                                         ├─ ask_sales_agent ──► savdo agenti
                                                         │     sales_summary, top_products
                                                         └─ ask_inventory_agent ──► ombor agenti
                                                               stock_levels, create_purchase_draft
n8n (09:00) ──► GET /report/daily ──► Telegram
```

## Ishga tushirish

Kerak: Java 21, Maven 3.8+.

```bash
cp .env.example .env        # keyin .env ni to'ldiring
mvn package                 # testlar + target/savdo-agent.jar
```

Claude API'ga kirish: `ant auth login   # or set ANTHROPIC_API_KEY, ant CLI: https://platform.claude.com/docs/en/cli-sdks-libraries/cli/quickstart`

```bash
java -jar target/savdo-agent.jar console   # konsolda savol-javob
java -jar target/savdo-agent.jar bot       # Telegram bot + hisobot endpointi
java -jar target/savdo-agent.jar report    # kunlik hisobotni chiqarish (AI'siz)
```

Birinchi ishga tushishda `data/` papkasida namunaviy baza yaratiladi: 8 ta mahsulot va 30 kunlik sotuv.

Namuna savollar:
- Bugun qancha sotdik?
- Oxirgi hafta eng ko'p sotilgan 3 ta mahsulot qaysi?
- Nima kam qoldi? Kerakli xaridlarga qoralama tayyorla.

Standart model: `claude-opus-5-6` (`CLAUDE_MODEL` bilan o'zgartiriladi). Model so'rovni rad etsa, server tomonidagi `fallbacks` zaxira modelga o'tkazadi.

## Telegram

1. @BotFather → `/newbot` → olingan tokenni `.env` dagi `TELEGRAM_BOT_TOKEN` ga yozing.
2. `java -jar target/savdo-agent.jar bot` ni ishga tushirib, botga istalgan xabar yozing. U chat ID'ingizni aytadi.
3. Shu ID'ni `TELEGRAM_ALLOWED_CHAT_IDS` ga yozib, botni qayta ishga tushiring. Boshqalarga bot javob bermaydi.

## n8n kunlik hisobot

1. n8n: `npx n8n` (yoki Docker), keyin http://localhost:5678 ni oching.
2. Workflows → Import from File → `n8n/kunlik-hisobot.json`.
3. "Hisobotni olish" tuguni standart holatda `http://127.0.0.1:8091/report/daily` ga autentifikatsiyasiz murojaat qiladi: endpoint faqat 127.0.0.1 da tinglaydi.
   n8n Docker'da bo'lsa, URL'ni `http://host.docker.internal:8091/report/daily` qiling, `.env` da `REPORT_HOST=0.0.0.0` va `REPORT_TOKEN` qo'ying, tugunga esa `X-Report-Token` sarlavhasini qo'shing.
4. "Telegram'ga yuborish" tuguni: Telegram credential (bot tokeni) va `chatId` ni kiriting.
5. "Execute workflow" bilan sinab ko'ring, keyin workflow'ni Active qiling.

### Savol formasi (n8n → agent)

`n8n/savol-formasi.json`: n8n formasi savolni `POST http://agent:8091/ask` ga yuboradi, javobni formada ko'rsatadi va Telegram'ga nusxa yuboradi.
`/ask` faqat ichki Docker tarmog'ida ochiq (yoki `127.0.0.1`), `REPORT_TOKEN` berilsa `X-Report-Token` talab qilinadi.

## Testlar

```bash
mvn test
```

Testlar Claude API'ni chaqirmaydi: asboblar, `/tasdiq` oqimi, ruxsatlar va hisobot endpointi tekshiriladi.

## Kod tuzilishi

| Fayl | Vazifasi |
|---|---|
| `core/Agent.java` | Bitta agent: tizim ko'rsatmasi, asboblar va tool use sikli |
| `core/Team.java` | Bosh agent va ikkita yordamchi agentni bog'lash |
| `core/AgentTool.java` | Asbob interfeysi |
| `tools/*` | SQL asboblari: sotuv, reyting, qoldiq, xarid qoralamasi |
| `telegram/*` | Bot API (long polling) va buyruqlar |
| `report/*` | Kunlik hisobot va n8n uchun HTTP endpoint |

Batafsil tushuntirish: [docs/TUSHUNTIRISH.md](docs/TUSHUNTIRISH.md).

## Serverga joylash (Docker)

```bash
scp target/savdo-agent.jar deploy/docker-compose.yml server:/opt/savdo-agent/
# serverda /opt/savdo-agent/.env (chmod 600): ANTHROPIC_API_KEY, TELEGRAM_BOT_TOKEN, TELEGRAM_ALLOWED_CHAT_IDS
cd /opt/savdo-agent && sudo docker compose up -d
```

Agent tashqariga port ochmaydi. n8n faqat `127.0.0.1:5680` da: `ssh -L 5680:127.0.0.1:5680 server` → http://localhost:5680.
Serverdagi workflow URL: `http://agent:8091/report/daily`. Bitta bot tokeni bilan bir vaqtda faqat bitta joyda ishga tushiring.
