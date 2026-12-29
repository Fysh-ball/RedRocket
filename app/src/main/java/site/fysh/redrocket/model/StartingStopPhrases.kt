package site.fysh.redrocket.model

import site.fysh.redrocket.ui.startingStopPhrases

/**
 * Fills the stop list with the region's test phrases, once, on a new install. An app that was
 * already in use keeps its list as it is. Either way [markDecided] ends it, so a phrase the
 * person turns off never comes back.
 */
suspend fun fillStopPhrasesOnce(
    dao: BlockPhraseDao,
    countryCode: String,
    alreadyDecided: Boolean,
    isNewInstall: Boolean,
    markDecided: suspend () -> Unit
) {
    if (alreadyDecided) return
    if (isNewInstall) startingStopPhrases(countryCode).forEach { dao.insert(BlockPhrase(phrase = it)) }
    markDecided()
}
