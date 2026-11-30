# Лабораторна робота №4 — Virtual Threads & Performance Benchmarking

## Варіант 0

V = N mod 3
N = 3
V = 0

## Опис проєкту

`FlightHotelAggregator.aggregateOffers(SearchQuery)` перевіряє IATA-коди (формат `[A-Z]{3}`, різні origin та destination), дату (строго після сьогодні, не пізніше ніж через рік включно), паралельно опитує SkyScanner, Booking та Expedia. Провайдери є симуляціями, реальних мережевих запитів немає. Затримка 200–800 мс, ймовірність `RuntimeException("Provider timeout")` — 15% для кожного провайдера. Успішні пропозиції (1–3 від кожного успішного провайдера) мають ціну 50.00–2500.00 USD і рейтинг 1.0–5.0. Помилки тайм-ауту ігноруються; інші несподівані помилки не приховуються. Результат містить вхідний запит, список пропозицій, `TRACE-FLIGHT-` + UUID та час виконання. Якщо всі провайдери недоступні, повертається порожній список.

## Реалізації

- `ThreadPoolAggregator`: спільний `ThreadPoolExecutor` на 10 платформних потоків. Для кожного запиту запускаються три підзадачі, результати об'єднуються через `Future.get()`.
- `CompletableFutureAggregator`: `supplyAsync`, `exceptionally`, `allOf`, `thenApply`; окремий executor на 10 платформних потоків. `aggregateOffersAsync` повертає future без очікування; синхронний `aggregateOffers` виконує `join()` для сумісності з API методички. За замовчуванням провайдер використовує `Thread.sleep()`, як у завданні: композиція неблокуюча, але саме імітоване I/O блокує робочий потік. Додатковий режим `--async-timer` моделює справжнє неблокуюче I/O через заплановане завершення future без `sleep`.
- `VirtualThreadAggregator`: `Executors.newVirtualThreadPerTaskExecutor()`, окремий віртуальний потік на підзадачу. Блокуючі виклики залишаються простими, без ручної асинхронної композиції.

Усі executor-и закриваються через `try-with-resources` у бенчмарку. Класи знаходяться в `ua.kpi.comsys.vthreads`. Валідація синтаксична: не здійснюється перевірка коду за реєстром IATA. Сьогоднішня дата виключена через вимогу «у майбутньому».

## Запуск

git clone https://github.com/777anna777/lab4.git
cd lab4

запуск модульних тестів:
gradle clean test

запуск навантажувальних тестувань:
build/reports/tests/test/index.html
