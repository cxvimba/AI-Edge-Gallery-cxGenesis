---
name: schedule-notification
description: Планирование системного уведомления на определенную дату/время или с ежедневным повтором.
---

# Создание уведомления

## Инструкции

1. Если уведомление не повторяется ежедневно, сначала вызови `run_intent` с `intent`: "get_current_date_and_time" для расчета точного времени.
2. Вызови `run_intent` со следующими параметрами:
  - `intent`: schedule_notification
  - `parameters`: JSON-строка с полями:
    - `title`: заголовок уведомления (String).
    - `message`: текст сообщения (String).
    - `hour`: час (0-23) (Integer).
    - `minute`: минута (0-59) (Integer).
    - `repeat_daily`: true если повторять каждый день в это время (Boolean).