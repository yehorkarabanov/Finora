package com.yehor.finora.domain.operation

import com.yehor.finora.domain.model.OperationType

/** The newest operation a "repeat last" shortcut can duplicate. */
data class RepeatSource(val operationId: Long, val type: OperationType)
