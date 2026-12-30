package tellyum.app

/** Called once, after the database is open. Each part of the app sets itself up in a line of its own. */
suspend fun startParts(a: App) {
    // plan:
    a.companion.helpers += a.bend::talk; a.companion.after += a.bend::saved
    // pills:
    Reminders.start(a); val pills = PillChat(a); a.companion.helpers.add { s, o -> pills.answer(s, o) }
    // steps:
    // places:
    Places.plan(a); a.companion.helpers.add { s, _ -> wayAnswer(a, s) }
}
