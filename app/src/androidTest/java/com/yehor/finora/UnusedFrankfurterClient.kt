package com.yehor.finora

import com.yehor.finora.data.rates.FrankfurterClient

/** For tests that build a RateRepository but never start it, so no request is ever made. */
object UnusedFrankfurterClient : FrankfurterClient("http://unused.invalid")
