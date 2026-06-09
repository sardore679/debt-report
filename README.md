# Qarzdorlik CRM Telegram Bot

Java 17 + Spring Boot asosidagi real biznes uchun mo'ljallangan qarzdorlik boshqaruv tizimi. Bot apteka, klinika, do'kon va qarz beruvchi bizneslarda debtor lifecycle, payment receipts, reminders va admin boshqaruvini Telegram ichida olib boradi.

## Asosiy imkoniyatlar

- Admin wizard orqali qarzdor qo'shish
- Inline keyboard asosidagi admin va user menyular
- Qarzdorlar ro'yxati, detail, qidiruv va pagination
- Statistikalar: haftalik, oylik, yillik, paid/unpaid/partial
- Telefon bo'yicha qarzni yangilash va o'chirish
- Bank karta ma'lumotlari boshqaruvi
- User receipt yuborishi va admin approval flow
- Excel va PDF export
- Scheduler orqali deadline reminder va admin alert
- Audit log, conversation session, clean service architecture

## Texnologiyalar

- Java 17
- Spring Boot 3.4.4
- Spring Web, Spring Data JPA, Validation, Actuator
- Flyway
- PostgreSQL default, MySQL uchun alohida migration mavjud
- Telegram Bot API bilan custom HTTP integration
- Apache POI va OpenPDF

## Arxitektura

Paketlar quyidagicha ajratilgan:

- `controller` - REST controller qatlam
- `service` - biznes logika
- `repository` - JPA repository qatlam
- `dto` - API va servislararo DTO lar
- `domain.entity` / `domain.enums` - model qatlam
- `service.telegram` - polling, callback routing, inline keyboard va notification

## Muhit sozlamalari

1. `.env.example` nusxasidan `.env` yarating.
2. Kamida quyidagilarni to'ldiring:

```env
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/qarzdorlik_db
SPRING_DATASOURCE_USERNAME=postgres
SPRING_DATASOURCE_PASSWORD=postgres
APP_TELEGRAM_TOKEN=your_real_bot_token
APP_TELEGRAM_BOT_USERNAME=your_bot_username
APP_BOOTSTRAP_ADMIN_PHONES=998901234567
APP_REMINDER_DAYS_BEFORE=3
APP_STORAGE_UPLOAD_DIR=./storage
APP_FLYWAY_LOCATIONS=classpath:db/migration
```

Admin bootstrap ishlashi uchun `APP_BOOTSTRAP_ADMIN_PHONES` ichidagi raqam bilan `/start` qilinadi va shu raqam botga yuboriladi.

## PostgreSQL bilan ishga tushirish

```bash
./mvnw spring-boot:run
```

Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

## MySQL bilan ishga tushirish

`.env` ichida datasource URL ni MySQL ga almashtiring va Flyway location ni quyidagicha belgilang:

```env
SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/qarzdorlik_db?useSSL=false&serverTimezone=Asia/Tashkent
SPRING_DATASOURCE_USERNAME=root
SPRING_DATASOURCE_PASSWORD=secret
APP_FLYWAY_LOCATIONS=classpath:db/mysql
```

## Docker orqali ishga tushirish

```bash
docker compose up --build
```

`docker-compose.yml` PostgreSQL bilan birga app’ni ko'taradi.

## Telegram oqimlari

### Admin

- `/start` → telefon raqam yuboradi
- `➕ Qarzdor qo'shish` → step-by-step wizard
- `📋 Ro'yxat` → pagination + detail
- `📊 Statistikalar` → dashboard
- `💰 Filter` → summa bo'yicha saralash
- `📱 To'lov yangilash` → telefon bo'yicha full/partial update
- `🧾 Cheklar` → pending receipt approval
- `🔍 Qidiruv` → ism yoki telefon
- `📤 Export` → Excel/PDF

### User

- `/start` → telefon raqam yuboradi
- `📊 Mening qarzim` → agregat dashboard
- `⏳ Muddat` → qolgan kun va motivatsion matn
- `💳 To'lov qilish` → debt tanlash, summa, receipt photo
- `📜 To'lov tarixi` → oxirgi paymentlar

## REST endpointlar

Internal integration yoki keyingi admin-panel uchun:

- `GET /api/system/ping`
- `GET /api/admin/debts`
- `GET /api/admin/debts/{id}`
- `POST /api/admin/debts`
- `PATCH /api/admin/debts/payment`
- `DELETE /api/admin/users/{phone}`
- `GET /api/admin/stats`
- `GET /api/admin/payments/pending`
- `POST /api/admin/payments/approve`
- `GET /api/admin/export/{format}`
- `GET /api/users/{phone}/dashboard`
- `GET /api/users/{phone}/payments`

Admin REST endpointlari uchun `X-Admin-Phone` header ishlatiladi.

## Build va test

```bash
./mvnw test
./mvnw -DskipTests package
```

Windows:

```powershell
.\mvnw.cmd test
.\mvnw.cmd -DskipTests package
```

## Muhim eslatmalar

- Bot token hardcode qilinmagan.
- Receipt va debt image’lar Telegram `file_id` orqali saqlanadi.
- Scheduler daily reminder yuboradi.
- Audit log barcha asosiy amallarni yozadi.
- Katta production deployment uchun reverse proxy, secrets manager va real auth gateway qo'shish tavsiya qilinadi.
