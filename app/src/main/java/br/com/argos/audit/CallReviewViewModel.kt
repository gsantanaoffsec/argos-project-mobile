package br.com.argos.audit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import br.com.argos.audit.domain.CallReview
import br.com.argos.audit.domain.GrantSnapshot

internal class CallReviewViewModel : ViewModel() {
    data class Session(val id: Int, val review: CallReview = CallReview())

    var session by mutableStateOf<Session?>(null)
        private set
    private var nextId = 0

    fun start() {
        if (session == null) session = Session(++nextId)
    }

    fun stop() {
        session = null
    }

    fun accept(sessionId: Int?, snapshot: GrantSnapshot) {
        val current = session ?: return
        if (current.id == sessionId) session = current.copy(review = current.review.accept(snapshot))
    }
}
