# Agent.java va Team.java: qatorma-qator

Bu hujjat suhbatda kodni o'z so'zingiz bilan tushuntirib berishingiz uchun yozilgan.

## Asosiy g'oya: tool use

Claude kodni o'zi bajarmaydi. Biz unga asboblar ro'yxatini beramiz: nomi, tavsifi va kiritma sxemasi (JSON Schema).
Claude javobida `tool_use` blokini qaytarib, qaysi asbobni qanday qiymat bilan chaqirish kerakligini aytadi.
Dastur asbobni bajaradi va natijani `tool_result` qilib qaytaradi. Claude yakuniy javob yozguncha sikl shunday davom etadi.

```
savol ─► Claude ─► tool_use(top_products, {limit:3}) ─► Java SQL'ni bajaradi
                                                         │
          Claude ◄─ tool_result("1. Non — 1290 dona …") ◄┘
             │
             └─► yakuniy matn (stop_reason = end_turn)
```

## AgentTool.java

| Qism | Ma'nosi |
|---|---|
| `name()` | Claude ko'radigan nom (`top_products`). U shu nom bilan chaqiradi. |
| `description()` | Claude asbobni **qachon** ishlatishni faqat shu matndan biladi. Yaxshi tavsif = to'g'ri tanlov. |
| `properties()`, `required()` | Kiritma sxemasi. Claude qiymatlarni shu shaklda yuboradi. |
| `run(Map)` | Haqiqiy ish: SQL so'rov. Noto'g'ri kiritmada `IllegalArgumentException` tashlanadi. |

## Agent.java

**Maydonlar.** Har bir agentda o'z `systemPrompt`i, faqat o'ziga kerakli `tools`, `effort` (qancha chuqur o'ylashi) va `maxSteps` bor.
`maxSteps` cheksiz siklga tushib qolishdan himoya qiladi.

**`ask(question)` — so'rovni yig'ish:**
- `.model(model)`: standart holatda `claude-opus-5-6`.
- `.maxTokens(16000L)`: javob uzunligining yuqori chegarasi.
- `.system(systemPrompt)`: agentning roli va qoidalari, masalan "raqamni to'qima".
- `.outputConfig(... effort ...)`: bosh agentda `MEDIUM`, yordamchilarda `LOW`. Oddiy ishda past effort arzonroq va tezroq.
- `.addBeta(SERVER_SIDE_FALLBACK_…)` va `.fallbacksDefault()`: model so'rovni rad etsa, server o'zi zaxira modelda qayta urinadi.
- `.addUserMessage(question)`: foydalanuvchi savoli.
- `tools.values().forEach(t -> params.addTool(toApiTool(t)))`: har bir asbob ta'rifi so'rovga qo'shiladi.

**Sikl (`for step = 1..maxSteps`):**
1. `client.beta().messages().create(params.build())`: Claude'ga so'rov.
2. `params.addMessage(response)`: Claude javobi tarixga qo'shiladi. API holatni saqlamaydi, shuning uchun har safar butun suhbat yuboriladi.
3. `stop_reason` tekshiriladi:
   - `TOOL_USE`: Claude asbob so'radi → `runTools` bajaradi → natijalar **bitta** user xabarida qaytariladi → `continue`.
   - `PAUSE_TURN`: server ishni to'xtatib turibdi → yana yuboramiz.
   - `REFUSAL`: rad etildi → muloyim javob.
   - Boshqasi (`END_TURN`): yakuniy matnni qaytaramiz.
4. Chegaraga yetsa: "Javobni N qadamda topa olmadim".

**`runTool(use)`:**
- `tools.get(use.name())`: nom bo'yicha asbob topiladi. Claude yo'q asbobni so'rasa, xato qaytadi.
- `use._input().convert(Map.class)`: Claude yuborgan JSON kiritma `Map` ga aylantiriladi.
- `log.accept(...)`: konsolga `[ombor] → stock_levels {only_low=true}` chiqadi. Demo videoda agent nima qilayotgani ko'rinadi.
- Xato bo'lsa, `isError(true)` bilan qaytariladi. Claude xatoni ko'rib, kiritmani o'zi tuzatadi. Masalan, `limit: 20` → "1 dan 10 gacha bo'lishi kerak" → `limit: 10`.

**`toApiTool`:** bizning `AgentTool` ni SDK'ning `BetaTool` ta'rifiga (nom, tavsif, JSON Schema) aylantiradi.

## Team.java

**Prompt'lar.**
- `LEAD_PROMPT`: bosh agent qaysi savolni kimga berishni biladi. Raqamni faqat mutaxassislardan oladi va xaridni tasdiqlay olmaydi.
- `SALES_PROMPT` va `INVENTORY_PROMPT`: "faqat asbob natijasidagi raqamlarni ishlat". Ombor agentiga "faqat qoralama yarat" deyilgan.

**Konstruktor.** Uchta `Agent` yaratiladi:
- `savdo`: `sales_summary` va `top_products` asboblari, effort `LOW`.
- `ombor`: `stock_levels` va `create_purchase_draft` asboblari, effort `LOW`.
- `bosh`: bazaga asbobi yo'q. Ikkita asbobi bor: `ask_sales_agent` va `ask_inventory_agent`.

**`delegate(...)`.** Butun orkestratsiya shu kichik metodda: yordamchi agent oddiy asbobga o'ralgan.
Bosh agent `ask_sales_agent({question: "..."})` ni chaqirganda `helper.ask(question)` ishlaydi.
Yordamchi o'z siklini o'tkazib, matnli javob qaytaradi. Bu javob bosh agent uchun `tool_result` bo'ladi.
Savol ikkala sohaga tegishli bo'lsa, Claude ikkala asbobni bitta javobda chaqirishi mumkin.

## Xavfsizlik qatlamlari

1. **Asbob yo'q.** Tasdiqlash (`PurchaseService.approve`) hech qaysi agent asbobiga ulanmagan. AI uni jismonan chaqira olmaydi.
2. **Odam tasdig'i.** `/tasdiq <id>` faqat `BotCommands` da ishlaydi va faqat `TELEGRAM_ALLOWED_CHAT_IDS` dagi chatlar uchun.
3. **Holat tekshiruvi.** `UPDATE … WHERE status = 'DRAFT'`: qoralama ikki marta tasdiqlanmaydi.
4. **Qadam chegarasi.** `maxSteps` cheksiz sikl va ortiqcha xarajatni to'xtatadi.
5. **Raqamlar SQL'dan.** Prompt'da "to'qima" deyilgan. Bu xavfni kamaytiradi, lekin to'liq yo'qotmaydi, shuning uchun javoblar test savollar bilan tekshiriladi.

## Yangi asbob qanday qo'shildi (top_products)

1. `TopProductsTool implements AgentTool`: nom, tavsif, sxema (`limit` 1–10, `days` 1–365).
2. SQL: `GROUP BY` mahsulot, `ORDER BY` miqdor ↓, summa ↓, nom. Teng holatda ham natija har doim bir xil.
3. `Main.buildTeam` da savdo agentining asboblar ro'yxatiga qo'shildi. Prompt'ni o'zgartirish shart emas: Claude tavsifni o'qib, o'zi ishlatadi.
4. `TopProductsToolTest`: standart top-3, `limit`/`days`, teng miqdor, davrdan tashqari sotuv, noto'g'ri kiritma.

## Suhbatda berilishi mumkin bo'lgan savollar

- **Nega bitta agent emas?** Bu demoda bittasi ham yetardi. Asboblar ko'payganda bo'lish foydali: har agentning tanlovi kichik va aniq bo'ladi. Narxi: ko'proq so'rov, xarajat va kutish.
- **Nega kunlik hisobotda AI yo'q?** Raqamlar SQL'dan to'g'ridan-to'g'ri olinadi: arzon, tez va doim bir xil. AI faqat erkin savollar uchun kerak.
- **Nega n8n?** Jadval bo'yicha ishga tushirish va Telegram'ga yuborish n8n'da bir necha tugun bilan qilinadi. Mantiq va testlar esa Java'da qoladi.
