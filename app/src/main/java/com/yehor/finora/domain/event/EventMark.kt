package com.yehor.finora.domain.event

/** What an expense says about the event it is a purchase of. */
data class EventMark(val eventId: Long, val name: String, val isSplit: Boolean)
