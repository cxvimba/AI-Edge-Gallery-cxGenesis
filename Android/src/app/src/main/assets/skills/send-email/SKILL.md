---
name: send-email
description: Отправка электронного письма (Email).
---

# Отправка Email

## Инструкции

Вызови инструмент `run_intent` со следующими параметрами:

- `intent`: send_email
- `parameters`: JSON-строка со следующими полями:
  - `extra_email`: адрес получателя (String).
  - `extra_subject`: тема письма (String).
  - `extra_text`: тело письма (String).