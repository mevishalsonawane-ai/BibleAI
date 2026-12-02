package org.bibleai

val serviceActivities = linkedMapOf(
    "Gathering" to listOf("Welcome", "Call to worship", "Entrance procession", "Opening prayer", "Greeting of peace"),
    "Music" to listOf("Praise and worship", "Opening hymn", "Choir anthem", "Offertory hymn", "Closing hymn"),
    "Word" to listOf("First reading", "Responsorial psalm", "Second reading", "Gospel reading", "Sermon", "Homily", "Testimony"),
    "Prayer" to listOf("Prayer of confession", "Assurance of pardon", "Creed", "Intercessions", "Lord’s Prayer", "Silent prayer", "Thanksgiving"),
    "Table and sacraments" to listOf("Offering", "Presentation of gifts", "Eucharistic prayer", "Holy Communion", "Baptism", "Dedication"),
    "Community" to listOf("Children’s message", "Announcements", "Volunteer recognition", "Blessing", "Benediction", "Dismissal", "Fellowship")
)

val serviceOutlines = linkedMapOf(
    "Sunday worship" to listOf("Welcome", "Opening prayer", "Praise and worship", "Gospel reading", "Sermon", "Offering", "Announcements", "Benediction"),
    "Communion service" to listOf("Call to worship", "Prayer of confession", "Gospel reading", "Homily", "Intercessions", "Holy Communion", "Thanksgiving", "Dismissal"),
    "Prayer meeting" to listOf("Opening prayer", "Praise and worship", "First reading", "Testimony", "Intercessions", "Silent prayer", "Blessing"),
    "Family worship" to listOf("Welcome", "Opening hymn", "Children’s message", "Gospel reading", "Sermon", "Closing hymn", "Blessing")
)

fun assignmentChoices(members: Set<String>, items: List<ServiceItem>) =
    (members.sorted() + items.map { it.person }.filter { it.isNotBlank() } +
        listOf("Pastor", "Priest", "Worship leader", "Choir", "Reader", "Usher")).distinct()

fun moveActivity(items: List<ServiceItem>, index: Int, offset: Int): List<ServiceItem> {
    val destination = index + offset
    if (index !in items.indices || destination !in items.indices) return items
    return items.toMutableList().also { it.add(destination, it.removeAt(index)) }
}
