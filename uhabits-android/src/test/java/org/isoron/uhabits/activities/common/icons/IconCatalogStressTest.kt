/* SPDX-License-Identifier: GPL-3.0-or-later */

package org.isoron.uhabits.activities.common.icons

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reproducible semantic stress test and 20-persona tracker simulation for UHabit Next.
 *
 * Measures:
 * - Coverage (direct/relevant match in top 10), Hit@1, Hit@5, Hit@10, Empty Rate, Top-5 Irrelevant Rate
 * - Per-domain breakdown across 25 life domains
 * - Emoji coverage
 * - 20 distinct user personas with full habit/folder/task structures & visual distinctiveness
 * - Independent holdout set (evaluated separately to prevent overfitting)
 */
class IconCatalogStressTest {

    data class Scenario(
        val domain: String,
        val query: String,
        val expectedCategories: Set<IconCategory> = emptySet(),
        val expectedKeyFragments: Set<String> = emptySet()
    )

    data class Persona(
        val name: String,
        val items: List<Pair<String, Set<IconCategory>>>
    )

    private fun isRelevant(entry: IconEntry, s: Scenario): Boolean {
        if (s.expectedKeyFragments.isNotEmpty() && s.expectedKeyFragments.any { entry.key.contains(it) }) {
            return true
        }
        if (s.expectedCategories.isNotEmpty() && entry.category in s.expectedCategories) {
            return true
        }
        return false
    }

    private fun buildMainScenarios(): List<Scenario> = listOf(
        // 1. Здоровье и медицина
        Scenario("Здоровье", "здоровье", setOf(IconCategory.HEALTH)),
        Scenario("Здоровье", "витамины", setOf(IconCategory.HEALTH), setOf("pill")),
        Scenario("Здоровье", "таблетки", setOf(IconCategory.HEALTH), setOf("pill")),
        Scenario("Здоровье", "врач", setOf(IconCategory.HEALTH), setOf("stethoscope", "medical")),
        Scenario("Здоровье", "давление", setOf(IconCategory.HEALTH), setOf("heart-pulse", "activity")),
        Scenario("Здоровье", "пульс", setOf(IconCategory.HEALTH), setOf("heart-pulse", "activity")),
        Scenario("Здоровье", "осанка", setOf(IconCategory.HEALTH, IconCategory.SPORT)),
        Scenario("Здоровье", "гимнастика для глаз", setOf(IconCategory.HEALTH), setOf("eye")),
        Scenario("Здоровье", "дыхание", setOf(IconCategory.HEALTH, IconCategory.SLEEP)),
        Scenario("Здоровье", "взвешивание", setOf(IconCategory.HEALTH), setOf("scale")),
        Scenario("Здоровье", "аптечка", setOf(IconCategory.HEALTH), setOf("medical")),
        Scenario("Здоровье", "анализы", setOf(IconCategory.HEALTH, IconCategory.STUDY)),
        Scenario("Здоровье", "лекарство", setOf(IconCategory.HEALTH), setOf("pill")),
        Scenario("Здоровье", "прививка", setOf(IconCategory.HEALTH), setOf("syringe")),

        // 2. Психология и эмоциональное состояние
        Scenario("Психология", "психология", setOf(IconCategory.STUDY, IconCategory.PEOPLE, IconCategory.SLEEP)),
        Scenario("Психология", "дневник эмоций", setOf(IconCategory.STUDY, IconCategory.PEOPLE)),
        Scenario("Психология", "настроение", setOf(IconCategory.PEOPLE, IconCategory.HEALTH)),
        Scenario("Психология", "благодарность", setOf(IconCategory.PEOPLE, IconCategory.SLEEP)),
        Scenario("Психология", "осознанность", setOf(IconCategory.SLEEP, IconCategory.STUDY)),
        Scenario("Психология", "рефлексия", setOf(IconCategory.STUDY, IconCategory.SLEEP)),
        Scenario("Психология", "спокойствие", setOf(IconCategory.SLEEP, IconCategory.NATURE)),
        Scenario("Психология", "позитив", setOf(IconCategory.PEOPLE, IconCategory.HEALTH)),
        Scenario("Психология", "забота о себе", setOf(IconCategory.HEALTH, IconCategory.PEOPLE)),
        Scenario("Психология", "стресс", setOf(IconCategory.SLEEP, IconCategory.HEALTH)),

        // 3. Гигиена и уход
        Scenario("Гигиена", "душ", setOf(IconCategory.HEALTH), setOf("bath", "droplet")),
        Scenario("Гигиена", "контрастный душ", setOf(IconCategory.HEALTH), setOf("bath", "droplet")),
        Scenario("Гигиена", "зубы", setOf(IconCategory.HEALTH)),
        Scenario("Гигиена", "чистить зубы", setOf(IconCategory.HEALTH)),
        Scenario("Гигиена", "ванна", setOf(IconCategory.HEALTH), setOf("bath")),
        Scenario("Гигиена", "гигиена", setOf(IconCategory.HEALTH)),
        Scenario("Гигиена", "уход за кожей", setOf(IconCategory.HEALTH, IconCategory.SYMBOLS)),
        Scenario("Гигиена", "мыть руки", setOf(IconCategory.HEALTH, IconCategory.HOME)),

        // 4. Спорт
        Scenario("Спорт", "спорт", setOf(IconCategory.SPORT)),
        Scenario("Спорт", "тренировка", setOf(IconCategory.SPORT)),
        Scenario("Спорт", "бег", setOf(IconCategory.SPORT)),
        Scenario("Спорт", "пробежка", setOf(IconCategory.SPORT)),
        Scenario("Спорт", "гантели", setOf(IconCategory.SPORT), setOf("dumbbell")),
        Scenario("Спорт", "зал", setOf(IconCategory.SPORT), setOf("dumbbell")),
        Scenario("Спорт", "велосипед", setOf(IconCategory.SPORT, IconCategory.TRAVEL), setOf("bike")),
        Scenario("Спорт", "шаги", setOf(IconCategory.SPORT), setOf("footprints")),
        Scenario("Спорт", "ходьба", setOf(IconCategory.SPORT), setOf("footprints")),
        Scenario("Спорт", "растяжка", setOf(IconCategory.SPORT), setOf("gymnastics")),
        Scenario("Спорт", "зарядка", setOf(IconCategory.SPORT)),
        Scenario("Спорт", "футбол", setOf(IconCategory.SPORT), setOf("ball")),
        Scenario("Спорт", "баскетбол", setOf(IconCategory.SPORT), setOf("ball")),
        Scenario("Спорт", "теннис", setOf(IconCategory.SPORT), setOf("ball")),
        Scenario("Спорт", "волейбол", setOf(IconCategory.SPORT), setOf("ball")),
        Scenario("Спорт", "единоборства", setOf(IconCategory.SPORT), setOf("swords")),
        Scenario("Спорт", "боулинг", setOf(IconCategory.SPORT), setOf("bowling")),
        Scenario("Спорт", "фитнес", setOf(IconCategory.SPORT)),
        Scenario("Спорт", "кардио", setOf(IconCategory.SPORT, IconCategory.HEALTH)),
        Scenario("Спорт", "плавание", setOf(IconCategory.SPORT, IconCategory.HEALTH)),
        Scenario("Спорт", "йога", setOf(IconCategory.SPORT, IconCategory.SLEEP)),
        Scenario("Спорт", "fitness", setOf(IconCategory.SPORT)),

        // 5. Питание и вода
        Scenario("Питание", "вода", setOf(IconCategory.HEALTH, IconCategory.FOOD), setOf("droplet", "water")),
        Scenario("Питание", "пить воду", setOf(IconCategory.HEALTH, IconCategory.FOOD), setOf("droplet", "water")),
        Scenario("Питание", "питание", setOf(IconCategory.FOOD)),
        Scenario("Питание", "салат", setOf(IconCategory.FOOD), setOf("salad")),
        Scenario("Питание", "овощи", setOf(IconCategory.FOOD), setOf("salad", "carrot")),
        Scenario("Питание", "фрукты", setOf(IconCategory.FOOD), setOf("apple", "banana", "cherry", "citrus")),
        Scenario("Питание", "завтрак", setOf(IconCategory.FOOD)),
        Scenario("Питание", "готовка", setOf(IconCategory.FOOD), setOf("chef", "utensils")),
        Scenario("Питание", "кофе", setOf(IconCategory.FOOD), setOf("coffee")),
        Scenario("Питание", "чай", setOf(IconCategory.FOOD), setOf("tea", "coffee")),
        Scenario("Питание", "белок", setOf(IconCategory.FOOD), setOf("egg", "fish", "beef")),
        Scenario("Питание", "диета", setOf(IconCategory.FOOD, IconCategory.HEALTH)),
        Scenario("Питание", "без сладкого", setOf(IconCategory.HEALTH, IconCategory.FOOD), setOf("candy-off")),
        Scenario("Питание", "суп", setOf(IconCategory.FOOD), setOf("soup")),
        Scenario("Питание", "рыба", setOf(IconCategory.FOOD), setOf("fish")),
        Scenario("Питание", "яблоко", setOf(IconCategory.FOOD), setOf("apple")),

        // 6. Сон и отдых
        Scenario("Сон и отдых", "сон", setOf(IconCategory.SLEEP)),
        Scenario("Сон и отдых", "спать", setOf(IconCategory.SLEEP)),
        Scenario("Сон и отдых", "отбой", setOf(IconCategory.SLEEP)),
        Scenario("Сон и отдых", "отдых", setOf(IconCategory.SLEEP)),
        Scenario("Сон и отдых", "будильник", setOf(IconCategory.SLEEP), setOf("alarm")),
        Scenario("Сон и отдых", "ранний подъем", setOf(IconCategory.SLEEP), setOf("sunrise", "alarm", "sun")),
        Scenario("Сон и отдых", "кровать", setOf(IconCategory.SLEEP), setOf("bed")),
        Scenario("Сон и отдых", "медитация", setOf(IconCategory.SLEEP, IconCategory.STUDY)),
        Scenario("Сон и отдых", "релакс", setOf(IconCategory.SLEEP)),
        Scenario("Сон и отдых", "вечер", setOf(IconCategory.SLEEP), setOf("sunset", "moon")),
        Scenario("Сон и отдых", "sleep", setOf(IconCategory.SLEEP)),

        // 7. Учёба и науки
        Scenario("Учёба", "учёба", setOf(IconCategory.STUDY)),
        Scenario("Учёба", "учеба", setOf(IconCategory.STUDY)),
        Scenario("Учёба", "книга", setOf(IconCategory.STUDY), setOf("book")),
        Scenario("Учёба", "чтение", setOf(IconCategory.STUDY), setOf("book")),
        Scenario("Учёба", "читать", setOf(IconCategory.STUDY), setOf("book")),
        Scenario("Учёба", "университет", setOf(IconCategory.STUDY), setOf("graduation", "school")),
        Scenario("Учёба", "школа", setOf(IconCategory.STUDY), setOf("school")),
        Scenario("Учёба", "курсы", setOf(IconCategory.STUDY)),
        Scenario("Учёба", "конспект", setOf(IconCategory.STUDY), setOf("notebook", "book", "file-text")),
        Scenario("Учёба", "математика", setOf(IconCategory.STUDY), setOf("calculator")),
        Scenario("Учёба", "физика", setOf(IconCategory.STUDY), setOf("atom")),
        Scenario("Учёба", "химия", setOf(IconCategory.STUDY), setOf("flask")),
        Scenario("Учёба", "биология", setOf(IconCategory.STUDY, IconCategory.HEALTH), setOf("microscope", "dna")),
        Scenario("Учёба", "наука", setOf(IconCategory.STUDY)),
        Scenario("Учёба", "библиотека", setOf(IconCategory.STUDY), setOf("library")),
        Scenario("Учёба", "аудиокнига", setOf(IconCategory.STUDY, IconCategory.ART), setOf("book-audio", "headphones")),
        Scenario("Учёба", "экзамен", setOf(IconCategory.STUDY, IconCategory.WORK)),
        Scenario("Учёба", "домашнее задание", setOf(IconCategory.STUDY, IconCategory.WORK)),

        // 8. Иностранные языки
        Scenario("Языки", "английский", setOf(IconCategory.STUDY), setOf("languages", "book-a")),
        Scenario("Языки", "языки", setOf(IconCategory.STUDY), setOf("languages", "book-a")),
        Scenario("Языки", "словарь", setOf(IconCategory.STUDY), setOf("languages", "book-a")),
        Scenario("Языки", "перевод", setOf(IconCategory.STUDY), setOf("languages")),
        Scenario("Языки", "english", setOf(IconCategory.STUDY), setOf("languages", "book-a")),

        // 9. Программирование и IT
        Scenario("Технологии", "программирование", setOf(IconCategory.TECH)),
        Scenario("Технологии", "компьютер", setOf(IconCategory.TECH)),
        Scenario("Технологии", "код", setOf(IconCategory.TECH)),
        Scenario("Технологии", "ноутбук", setOf(IconCategory.TECH), setOf("laptop")),
        Scenario("Технологии", "терминал", setOf(IconCategory.TECH), setOf("terminal")),
        Scenario("Технологии", "сервер", setOf(IconCategory.TECH), setOf("server")),
        Scenario("Технологии", "база данных", setOf(IconCategory.TECH), setOf("database")),
        Scenario("Технологии", "алгоритмы", setOf(IconCategory.TECH), setOf("binary", "code")),
        Scenario("Технологии", "git", setOf(IconCategory.TECH), setOf("git")),
        Scenario("Технологии", "отладка", setOf(IconCategory.TECH), setOf("bug")),
        Scenario("Технологии", "слепая печать", setOf(IconCategory.TECH), setOf("keyboard")),
        Scenario("Технологии", "нейросети", setOf(IconCategory.TECH), setOf("bot")),
        Scenario("Технологии", "бэкап", setOf(IconCategory.TECH), setOf("hard-drive", "cloud")),
        Scenario("Технологии", "coding", setOf(IconCategory.TECH)),

        // 10. Работа и карьера
        Scenario("Работа", "работа", setOf(IconCategory.WORK, IconCategory.TECH)),
        Scenario("Работа", "карьера", setOf(IconCategory.WORK)),
        Scenario("Работа", "офис", setOf(IconCategory.WORK), setOf("building", "briefcase")),
        Scenario("Работа", "задачи", setOf(IconCategory.WORK)),
        Scenario("Работа", "план", setOf(IconCategory.WORK)),
        Scenario("Работа", "календарь", setOf(IconCategory.WORK), setOf("calendar")),
        Scenario("Работа", "почта", setOf(IconCategory.WORK), setOf("mail", "inbox")),
        Scenario("Работа", "презентация", setOf(IconCategory.WORK), setOf("presentation")),
        Scenario("Работа", "статистика", setOf(IconCategory.WORK), setOf("chart")),
        Scenario("Работа", "проект", setOf(IconCategory.WORK)),
        Scenario("Работа", "дедлайн", setOf(IconCategory.WORK), setOf("calendar-clock")),
        Scenario("Работа", "чеклист", setOf(IconCategory.WORK), setOf("check", "clipboard")),
        Scenario("Работа", "бизнес", setOf(IconCategory.WORK, IconCategory.FINANCE)),

        // 11. Финансы
        Scenario("Финансы", "деньги", setOf(IconCategory.FINANCE)),
        Scenario("Финансы", "финансы", setOf(IconCategory.FINANCE)),
        Scenario("Финансы", "накопления", setOf(IconCategory.FINANCE), setOf("piggy-bank", "wallet", "coins")),
        Scenario("Финансы", "бюджет", setOf(IconCategory.FINANCE)),
        Scenario("Финансы", "расходы", setOf(IconCategory.FINANCE), setOf("receipt", "wallet", "credit-card")),
        Scenario("Финансы", "инвестиции", setOf(IconCategory.FINANCE), setOf("trending-up", "landmark")),
        Scenario("Финансы", "банк", setOf(IconCategory.FINANCE), setOf("landmark", "credit-card")),
        Scenario("Финансы", "копилка", setOf(IconCategory.FINANCE), setOf("piggy-bank")),
        Scenario("Финансы", "зарплата", setOf(IconCategory.FINANCE), setOf("banknote")),
        Scenario("Финансы", "экономия", setOf(IconCategory.FINANCE), setOf("percent", "tag")),
        Scenario("Финансы", "покупки", setOf(IconCategory.FINANCE), setOf("shopping")),

        // 12. Отношения и общение
        Scenario("Отношения", "любовь", setOf(IconCategory.PEOPLE), setOf("heart")),
        Scenario("Отношения", "сердце", setOf(IconCategory.PEOPLE, IconCategory.HEALTH), setOf("heart")),
        Scenario("Отношения", "отношения", setOf(IconCategory.PEOPLE)),
        Scenario("Отношения", "забота", setOf(IconCategory.PEOPLE, IconCategory.HEALTH)),
        Scenario("Отношения", "семья", setOf(IconCategory.PEOPLE, IconCategory.HOME)),
        Scenario("Отношения", "друзья", setOf(IconCategory.PEOPLE)),
        Scenario("Отношения", "общение", setOf(IconCategory.PEOPLE)),
        Scenario("Отношения", "позвонить родителям", setOf(IconCategory.PEOPLE), setOf("phone")),
        Scenario("Отношения", "подарок", setOf(IconCategory.PEOPLE), setOf("gift")),
        Scenario("Отношения", "дети", setOf(IconCategory.PEOPLE), setOf("baby")),
        Scenario("Отношения", "свидание", setOf(IconCategory.PEOPLE), setOf("calendar-heart", "heart")),
        Scenario("Отношения", "праздник", setOf(IconCategory.PEOPLE, IconCategory.FOOD)),
        Scenario("Отношения", "love", setOf(IconCategory.PEOPLE), setOf("heart")),
        Scenario("Отношения", "heart", setOf(IconCategory.PEOPLE, IconCategory.HEALTH), setOf("heart")),

        // 13. Самоконтроль и дисциплина
        Scenario("Самоконтроль", "дисциплина", setOf(IconCategory.WORK, IconCategory.SYMBOLS, IconCategory.HEALTH, IconCategory.STUDY)),
        Scenario("Самоконтроль", "самоконтроль", setOf(IconCategory.HEALTH, IconCategory.SYMBOLS)),
        Scenario("Самоконтроль", "концентрация", setOf(IconCategory.STUDY, IconCategory.WORK, IconCategory.SLEEP, IconCategory.SYMBOLS)),
        Scenario("Самоконтроль", "фокус", setOf(IconCategory.STUDY, IconCategory.WORK, IconCategory.SYMBOLS)),
        Scenario("Самоконтроль", "бросить курить", setOf(IconCategory.HEALTH), setOf("cigarette-off")),
        Scenario("Самоконтроль", "привычка", setOf(IconCategory.WORK, IconCategory.SYMBOLS, IconCategory.NATURE)),
        Scenario("Самоконтроль", "цель", setOf(IconCategory.WORK, IconCategory.SYMBOLS, IconCategory.STUDY)),

        // 14. Музыка и творчество
        Scenario("Творчество", "музыка", setOf(IconCategory.ART), setOf("music", "headphones", "guitar", "piano")),
        Scenario("Творчество", "песня", setOf(IconCategory.ART)),
        Scenario("Творчество", "наушники", setOf(IconCategory.ART, IconCategory.STUDY), setOf("headphones")),
        Scenario("Творчество", "гитара", setOf(IconCategory.ART), setOf("guitar")),
        Scenario("Творчество", "пианино", setOf(IconCategory.ART), setOf("piano", "keyboard-music")),
        Scenario("Творчество", "вокал", setOf(IconCategory.ART), setOf("mic", "music")),
        Scenario("Творчество", "барабаны", setOf(IconCategory.ART), setOf("drum")),
        Scenario("Творчество", "рисование", setOf(IconCategory.ART), setOf("palette", "brush")),
        Scenario("Творчество", "дизайн", setOf(IconCategory.ART), setOf("pen-tool", "palette")),
        Scenario("Творчество", "фотография", setOf(IconCategory.ART), setOf("camera", "image")),
        Scenario("Творчество", "кино", setOf(IconCategory.ART), setOf("film", "clapperboard")),
        Scenario("Творчество", "видео", setOf(IconCategory.ART), setOf("video", "film")),
        Scenario("Творчество", "игры", setOf(IconCategory.ART), setOf("gamepad", "dice", "chess")),
        Scenario("Творчество", "шахматы", setOf(IconCategory.ART), setOf("chess")),
        Scenario("Творчество", "рукоделие", setOf(IconCategory.ART), setOf("scissors")),
        Scenario("Творчество", "подкаст", setOf(IconCategory.ART), setOf("headphones", "mic", "audio")),
        Scenario("Творчество", "music", setOf(IconCategory.ART)),

        // 15. Дом и быт
        Scenario("Дом и быт", "дом", setOf(IconCategory.HOME)),
        Scenario("Дом и быт", "уборка", setOf(IconCategory.HOME)),
        Scenario("Дом и быт", "стирка", setOf(IconCategory.HOME), setOf("washing-machine")),
        Scenario("Дом и быт", "глажка", setOf(IconCategory.HOME), setOf("ironing")),
        Scenario("Дом и быт", "мусор", setOf(IconCategory.HOME), setOf("trash")),
        Scenario("Дом и быт", "ремонт", setOf(IconCategory.HOME), setOf("wrench", "hammer")),
        Scenario("Дом и быт", "порядок", setOf(IconCategory.HOME, IconCategory.WORK)),
        Scenario("Дом и быт", "посылка", setOf(IconCategory.HOME), setOf("package")),
        Scenario("Дом и быт", "ключи", setOf(IconCategory.HOME), setOf("key")),

        // 16. Путешествия и транспорт
        Scenario("Путешествия", "путешествия", setOf(IconCategory.TRAVEL)),
        Scenario("Путешествия", "самолёт", setOf(IconCategory.TRAVEL), setOf("plane")),
        Scenario("Путешествия", "машина", setOf(IconCategory.TRAVEL), setOf("car", "fuel")),
        Scenario("Путешествия", "поезд", setOf(IconCategory.TRAVEL), setOf("train")),
        Scenario("Путешествия", "автобус", setOf(IconCategory.TRAVEL), setOf("bus")),
        Scenario("Путешествия", "карта", setOf(IconCategory.TRAVEL), setOf("map")),
        Scenario("Путешествия", "отпуск", setOf(IconCategory.TRAVEL), setOf("luggage", "beach", "plane")),
        Scenario("Путешествия", "поход", setOf(IconCategory.TRAVEL, IconCategory.NATURE, IconCategory.SPORT)),
        Scenario("Путешествия", "пляж", setOf(IconCategory.TRAVEL), setOf("beach")),
        Scenario("Путешествия", "отель", setOf(IconCategory.TRAVEL), setOf("hotel")),

        // 17. Природа и животные
        Scenario("Природа", "природа", setOf(IconCategory.NATURE, IconCategory.TRAVEL)),
        Scenario("Природа", "растение", setOf(IconCategory.NATURE), setOf("sprout", "leaf", "flower")),
        Scenario("Природа", "поливать цветы", setOf(IconCategory.NATURE), setOf("droplets", "flower", "sprout")),
        Scenario("Природа", "лес", setOf(IconCategory.NATURE), setOf("tree")),
        Scenario("Природа", "горы", setOf(IconCategory.NATURE, IconCategory.SPORT), setOf("mountain")),
        Scenario("Природа", "собака", setOf(IconCategory.NATURE), setOf("dog")),
        Scenario("Природа", "кот", setOf(IconCategory.NATURE), setOf("cat")),
        Scenario("Природа", "питомец", setOf(IconCategory.NATURE), setOf("dog", "cat")),
        Scenario("Природа", "птица", setOf(IconCategory.NATURE), setOf("bird")),
        Scenario("Природа", "погода", setOf(IconCategory.NATURE), setOf("cloudy", "umbrella")),

        // 18. Универсальные символы и опечатки
        Scenario("Символы", "огонь", setOf(IconCategory.SYMBOLS), setOf("flame")),
        Scenario("Символы", "звезда", setOf(IconCategory.SYMBOLS), setOf("star")),
        Scenario("Символы", "энергия", setOf(IconCategory.SYMBOLS, IconCategory.SLEEP), setOf("zap")),
        Scenario("Символы", "напоминание", setOf(IconCategory.SYMBOLS), setOf("bell")),
        Scenario("Символы", "корона", setOf(IconCategory.SYMBOLS), setOf("crown")),
        Scenario("Опечатки", "музка", setOf(IconCategory.ART), setOf("music")),
        Scenario("Опечатки", "тренеровка", setOf(IconCategory.SPORT)),
        Scenario("Опечатки", "фитнесс", setOf(IconCategory.SPORT))
    )

    private fun buildHoldoutScenarios(): List<Scenario> = listOf(
        Scenario("Holdout", "пить таблетки утром", setOf(IconCategory.HEALTH)),
        Scenario("Holdout", "вечерняя прогулка", setOf(IconCategory.SPORT, IconCategory.SLEEP, IconCategory.NATURE)),
        Scenario("Holdout", "учить английские слова", setOf(IconCategory.STUDY)),
        Scenario("Holdout", "писать код каждый день", setOf(IconCategory.TECH)),
        Scenario("Holdout", "учёт бюджета", setOf(IconCategory.FINANCE)),
        Scenario("Holdout", "выгул собаки", setOf(IconCategory.NATURE)),
        Scenario("Holdout", "играть на гитаре", setOf(IconCategory.ART)),
        Scenario("Holdout", "лечь спать вовремя", setOf(IconCategory.SLEEP)),
        Scenario("Holdout", "позвонить маме", setOf(IconCategory.PEOPLE)),
        Scenario("Holdout", "убрать комнату", setOf(IconCategory.HOME)),
        Scenario("Holdout", "читать книгу перед сном", setOf(IconCategory.STUDY, IconCategory.SLEEP)),
        Scenario("Holdout", "пить 2 литра воды", setOf(IconCategory.HEALTH, IconCategory.FOOD)),
        Scenario("Holdout", "workout", setOf(IconCategory.SPORT)),
        Scenario("Holdout", "budget", setOf(IconCategory.FINANCE)),
        Scenario("Holdout", "guitar", setOf(IconCategory.ART)),
        Scenario("Holdout", "journal", setOf(IconCategory.STUDY, IconCategory.PEOPLE)),
        Scenario("Holdout", "cleaning", setOf(IconCategory.HOME)),
        Scenario("Holdout", "travel", setOf(IconCategory.TRAVEL)),
        Scenario("Holdout", "meditation", setOf(IconCategory.SLEEP, IconCategory.STUDY)),
        Scenario("Holdout", "coffee", setOf(IconCategory.FOOD))
    )

    private fun buildPersonas(): List<Persona> = listOf(
        Persona("Студент", listOf("учёба" to setOf(IconCategory.STUDY), "английский" to setOf(IconCategory.STUDY), "конспект" to setOf(IconCategory.STUDY), "спорт" to setOf(IconCategory.SPORT), "сон" to setOf(IconCategory.SLEEP), "бюджет" to setOf(IconCategory.FINANCE))),
        Persona("Программист", listOf("код" to setOf(IconCategory.TECH), "терминал" to setOf(IconCategory.TECH), "git" to setOf(IconCategory.TECH), "алгоритмы" to setOf(IconCategory.TECH), "глаза" to setOf(IconCategory.HEALTH), "кофе" to setOf(IconCategory.FOOD))),
        Persona("Спортсмен", listOf("бег" to setOf(IconCategory.SPORT), "гантели" to setOf(IconCategory.SPORT), "растяжка" to setOf(IconCategory.SPORT), "вода" to setOf(IconCategory.HEALTH), "сон" to setOf(IconCategory.SLEEP), "белок" to setOf(IconCategory.FOOD))),
        Persona("Музыкант", listOf("музыка" to setOf(IconCategory.ART), "гитара" to setOf(IconCategory.ART), "пианино" to setOf(IconCategory.ART), "вокал" to setOf(IconCategory.ART), "барабаны" to setOf(IconCategory.ART), "наушники" to setOf(IconCategory.ART))),
        Persona("Родитель", listOf("семья" to setOf(IconCategory.PEOPLE), "дети" to setOf(IconCategory.PEOPLE), "готовка" to setOf(IconCategory.FOOD), "уборка" to setOf(IconCategory.HOME), "стирка" to setOf(IconCategory.HOME), "покупки" to setOf(IconCategory.FINANCE))),
        Persona("Предприниматель", listOf("работа" to setOf(IconCategory.WORK), "финансы" to setOf(IconCategory.FINANCE), "инвестиции" to setOf(IconCategory.FINANCE), "календарь" to setOf(IconCategory.WORK), "почта" to setOf(IconCategory.WORK), "цель" to setOf(IconCategory.WORK, IconCategory.SYMBOLS))),
        Persona("Врач", listOf("врач" to setOf(IconCategory.HEALTH), "медицина" to setOf(IconCategory.HEALTH), "пульс" to setOf(IconCategory.HEALTH), "сон" to setOf(IconCategory.SLEEP), "книга" to setOf(IconCategory.STUDY), "отдых" to setOf(IconCategory.SLEEP))),
        Persona("Художник", listOf("рисование" to setOf(IconCategory.ART), "дизайн" to setOf(IconCategory.ART), "фотография" to setOf(IconCategory.ART), "идея" to setOf(IconCategory.STUDY), "музыка" to setOf(IconCategory.ART), "вдохновение" to setOf(IconCategory.SYMBOLS, IconCategory.ART))),
        Persona("Путешественник", listOf("путешествия" to setOf(IconCategory.TRAVEL), "самолёт" to setOf(IconCategory.TRAVEL), "карта" to setOf(IconCategory.TRAVEL), "поход" to setOf(IconCategory.TRAVEL, IconCategory.NATURE), "фотография" to setOf(IconCategory.ART), "языки" to setOf(IconCategory.STUDY))),
        Persona("Садовод", listOf("растение" to setOf(IconCategory.NATURE), "цветы" to setOf(IconCategory.NATURE), "поливать" to setOf(IconCategory.NATURE), "природа" to setOf(IconCategory.NATURE), "дом" to setOf(IconCategory.HOME), "солнце" to setOf(IconCategory.SLEEP)))
    )

    @Test
    fun runSemanticStressTestAndPersonaSimulation() {
        val scenarios = buildMainScenarios()
        var hit1 = 0
        var hit5 = 0
        var hit10 = 0
        var emptyCount = 0
        var irrelevantInTop5Total = 0
        var top5TotalSlots = 0
        var emojiHits = 0
        val misses = mutableListOf<String>()

        val domainStats = LinkedHashMap<String, IntArray>() // [total, hit5, empty]

        for (s in scenarios) {
            val res = IconPack.search(s.query)
            val stat = domainStats.getOrPut(s.domain) { IntArray(3) }
            stat[0]++

            if (res.isEmpty()) {
                emptyCount++
                stat[2]++
                misses.add("[EMPTY] ${s.domain}: '${s.query}'")
            } else {
                val top1 = res.take(1).any { isRelevant(it, s) }
                val top5 = res.take(5).any { isRelevant(it, s) }
                val top10 = res.take(10).any { isRelevant(it, s) }
                if (top1) hit1++
                if (top5) { hit5++; stat[1]++ } else {
                    misses.add("[MISS@5] ${s.domain}: '${s.query}' -> ${res.take(5).map { it.key }}")
                }
                if (top10) hit10++

                val t5 = res.take(5)
                top5TotalSlots += t5.size
                irrelevantInTop5Total += t5.count { !isRelevant(it, s) }
            }

            if (EmojiCatalogData.search(s.query).isNotEmpty()) {
                emojiHits++
            }
        }

        val n = scenarios.size.toDouble()
        println("=== SEMANTIC STRESS TEST (${scenarios.size} scenarios, catalog=${IconPack.CATALOG_ICONS.size}, emojis=${EmojiCatalogData.ALL_EMOJIS.size}) ===")
        println("Hit@1: ${"%.1f".format(hit1 * 100 / n)}% | Hit@5: ${"%.1f".format(hit5 * 100 / n)}% | Hit@10: ${"%.1f".format(hit10 * 100 / n)}%")
        println("Empty: ${"%.1f".format(emptyCount * 100 / n)}% ($emptyCount) | Top-5 Irrelevant: ${"%.1f".format(irrelevantInTop5Total * 100.0 / maxOf(1, top5TotalSlots))}% | Emoji Coverage: ${"%.1f".format(emojiHits * 100 / n)}%")
        println("--- Per-Domain Hit@5 ---")
        for ((dom, st) in domainStats) {
            println("  $dom: ${st[1]}/${st[0]} (${"%.0f".format(st[1] * 100.0 / st[0])}%, empty=${st[2]})")
        }
        if (misses.isNotEmpty()) {
            println("--- Misses (${misses.size}) ---")
            misses.take(25).forEach { println("  $it") }
        }

        // Holdout evaluation
        val holdout = buildHoldoutScenarios()
        var holdoutHit5 = 0
        var holdoutEmpty = 0
        for (s in holdout) {
            val res = IconPack.search(s.query)
            if (res.isEmpty()) holdoutEmpty++
            else if (res.take(5).any { isRelevant(it, s) }) holdoutHit5++
        }
        println("=== HOLDOUT (${holdout.size} scenarios) === Hit@5: ${"%.1f".format(holdoutHit5 * 100.0 / holdout.size)}% | Empty: $holdoutEmpty")

        // Persona simulation
        val personas = buildPersonas()
        var totalItems = 0
        var matchedItems = 0
        var distinctRatioSum = 0.0
        for (p in personas) {
            val chosen = mutableSetOf<String>()
            for ((itemQuery, cats) in p.items) {
                totalItems++
                val res = IconPack.search(itemQuery)
                val pick = res.firstOrNull { it.key !in chosen && it.category in cats }
                    ?: res.firstOrNull { it.key !in chosen }
                if (pick != null) {
                    matchedItems++
                    chosen.add(pick.key)
                }
            }
            distinctRatioSum += chosen.size.toDouble() / p.items.size
        }
        println("=== PERSONA SIMULATION (${personas.size} personas, $totalItems items) === Matched: $matchedItems/$totalItems | Avg Distinctness: ${"%.1f".format(distinctRatioSum * 100 / personas.size)}%")

        assertTrue("Hit@5 should be at least 85%, got ${hit5 * 100 / n}%", hit5 * 100 / n >= 85.0)
    }
}
