package com.kottvse.suspiciouspigeon.data

/** Стартовые диалоги нужны только при самом первом запуске. Дальше всё хранит ChatStore. */
object SeedData {
    fun build(now: Long): SeedState {
        val chats = listOf(
            Chat("maria", "Мария Лебедева", ChatType.PERSONAL, "МЛ", unread = 2, favorite = true),
            Chat("neighbors", "Соседи", ChatType.GROUP, "С", unread = 4),
            Chat("city_news", "Городские новости", ChatType.CHANNEL, "ГН", "Перекрытие улицы в субботу", now - 7 * 60 * 60_000L),
            Chat("alexander", "Александр Воронов", ChatType.PERSONAL, "АВ"),
            Chat("book_club", "Книжный клуб", ChatType.GROUP, "КК", unread = 1),
            Chat("music_club", "Музыкальный клуб", ChatType.CHANNEL, "МК", "Новый плейлист недели", now - 3 * 24 * 60 * 60_000L),
            Chat("ekaterina", "Екатерина Смирнова", ChatType.PERSONAL, "ЕС"),
            Chat("dacha", "Поездка на дачу", ChatType.GROUP, "ПД", unread = 3),
            Chat("volunteers", "Волонтёры района", ChatType.CHANNEL, "В", "Сбор вещей открыт", now - 5 * 24 * 60 * 60_000L),
            Chat("dmitry", "Дмитрий Орлов", ChatType.PERSONAL, "ДО"),
            Chat("family", "Семья", ChatType.GROUP, "С", unread = 5, pinned = true),
            Chat("sapphire", "Sapphire Integrated", ChatType.SERVICE, "SI"),
        )
        val messages = linkedMapOf<String, MutableList<ChatMessage>>()

        fun add(
            chatId: String,
            sender: String,
            body: String,
            outgoing: Boolean,
            minutesAgo: Long,
            avatar: String? = null,
            replyTo: ChatMessage? = null,
            reactions: Map<String, Int> = emptyMap(),
            myReaction: String? = null,
            pinned: Boolean = false,
            mediaKind: String? = null,
            mediaSource: String? = null,
            stickerEmoji: String? = null,
            fileName: String? = null,
            fileSizeLabel: String = "Файл",
            fileMimeType: String? = null,
            durationMs: Long? = null,
            waveform: List<Int> = emptyList()
        ): ChatMessage {
            val list = messages.getOrPut(chatId) { mutableListOf() }
            val message = ChatMessage(
                id = "seed-$chatId-${list.size}",
                sender = sender,
                body = body,
                isOutgoing = outgoing,
                timestamp = now - minutesAgo * 60_000L,
                avatar = avatar ?: if (outgoing) "Я" else sender.take(2),
                replyToId = replyTo?.id,
                reactions = linkedMapOf<String, Int>().apply { putAll(reactions) },
                myReaction = myReaction,
                mediaKind = mediaKind,
                mediaSource = mediaSource,
                stickerEmoji = stickerEmoji,
                fileName = fileName,
                fileSizeLabel = fileSizeLabel,
                fileMimeType = fileMimeType,
                durationMs = durationMs,
                waveform = waveform.toMutableList(),
                isPinned = pinned
            )
            list.add(message)
            return message
        }

        // Мария: спокойный диалог за два дня, два закрепа и реакции.
        val mariaGreeting = add("maria", "Мария Лебедева", "Привет! Ты сегодня свободен?", false, 1640, "МЛ")
        add("maria", "Вы", "Привет! Да, после шести могу.", true, 1635)
        add("maria", "Мария Лебедева", "Отлично, давай тогда встретимся у парка 🙂", false, 1628, "МЛ")
        add("maria", "Вы", "Договорились. Напиши, когда будешь выходить.", true, 1620, pinned = true)
        val mariaDay = add("maria", "Мария Лебедева", "Как прошёл твой день?", false, 1560, "МЛ", replyTo = mariaGreeting)
        val mariaMood = add("maria", "Вы", "Насыщенно, но всё успел. А у тебя?", true, 1555)
        add("maria", "Мария Лебедева", "Тоже хорошо. Закончила дела и теперь отдыхаю.", false, 1552, "МЛ", replyTo = mariaMood)
        add("maria", "Вы", "Звучит заслуженно 😄", true, 1548, reactions = mapOf("🔥" to 1), myReaction = "🔥")
        add("maria", "Мария Лебедева", "К выходным обещают хорошую погоду.", false, 1540, "МЛ")
        add("maria", "Вы", "Отлично, тогда точно прогуляемся.", true, 1535)
        add("maria", "Мария Лебедева", "Буду примерно через десять минут.", false, 70, "МЛ")
        add("maria", "Вы", "Я уже рядом с входом в парк.", true, 65)
        add("maria", "Мария Лебедева", "Я уже выбрала столик у окна.", false, 28, "МЛ", pinned = true)
        add("maria", "Мария Лебедева", "Жду тебя после работы! Не задерживайся 😉", false, 20, "МЛ")

        // Беседа «Соседи».
        add("neighbors", "Мария Лебедева", "Собрание в четверг в 19:00, все смогут?", false, 1580, "МЛ", pinned = true)
        add("neighbors", "Вы", "Я смогу прийти после работы.", true, 1570, avatar = "Я")
        add("neighbors", "Екатерина Смирнова", "Отлично, тогда увидимся!", false, 1560, "ЕС")
        add("neighbors", "Илья Петров", "Доброе утро! Напоминаю про встречу во дворе.", false, 75, "ИП")
        add("neighbors", "Сергей Волков", "Я взял ключи от кладовой.", false, 60, "СВ")
        add("neighbors", "Илья Петров", "Кто заберёт посылку?", false, 30, "ИП")

        // Личные диалоги и небольшие беседы.
        val alex = add("alexander", "Александр Воронов", "Ты посмотрел новый фотоальбом?", false, 1510, "АВ")
        add("alexander", "Вы", "Да, кадры получились отличные!", true, 1495)
        add("alexander", "Александр Воронов", "Спасибо! Встретимся завтра у кофейни.", false, 1420, "АВ", replyTo = alex)

        add("book_club", "Анна Смирнова", "На следующей неделе обсуждаем «Мастера и Маргариту».", false, 3010, "АС", pinned = true)
        add("book_club", "Вы", "Отличный выбор, давно хотел перечитать.", true, 3000)
        add("book_club", "Екатерина Смирнова", "Я уже начала, первые главы захватывают.", false, 2980, "ЕС")
        add("book_club", "Анна Смирнова", "Книга уже у меня, можем начинать.", false, 200, "АС")

        add("ekaterina", "Екатерина Смирнова", "Привет! Спасибо за помощь с переездом.", false, 2120, "ЕС")
        add("ekaterina", "Вы", "Всегда пожалуйста!", true, 2110)
        add("ekaterina", "Екатерина Смирнова", "Спасибо большое 🙂", false, 2000, "ЕС")

        add("dacha", "Сергей Волков", "В субботу едем на дачу, кто с нами?", false, 6000, "СВ", pinned = true)
        add("dacha", "Вы", "Я в деле! Во сколько выезжаем?", true, 5990)
        add("dacha", "Мария Лебедева", "Могу взять продукты.", false, 5970, "МЛ")
        add("dacha", "Сергей Волков", "Выезжаем в 9:00", false, 5800, "СВ")

        add("dmitry", "Дмитрий Орлов", "Привет, давно не общались!", false, 15200, "ДО")
        add("dmitry", "Вы", "Привет! Давно. Как дела?", true, 15100)
        add("dmitry", "Дмитрий Орлов", "Созвонимся завтра", false, 14500, "ДО")

        add("family", "Мама", "Не забудьте позвонить бабушке!", false, 20000, "М", pinned = true)
        add("family", "Вы", "Обязательно позвоню!", true, 19900)
        add("family", "Мама", "Всем хорошего дня!", false, 19000, "М")

        add("sapphire", "Sapphire Integrated", "Добро пожаловать в Suspicious Pigeon!", false, 13000, "SI")
        add("sapphire", "Вы", "Спасибо!", true, 12950)
        add("sapphire", "Sapphire Integrated", "Добро пожаловать в мессенджер", false, 12500, "SI")

        chats.forEach { chat ->
            val list = messages[chat.id]
            if (!list.isNullOrEmpty() && chat.type != ChatType.CHANNEL) {
                val last = list.last()
                chat.lastMessage = ChatStore.preview(chat, last)
                chat.lastMessageAt = last.timestamp
            }
        }
        return SeedState(chats, messages)
    }
}
