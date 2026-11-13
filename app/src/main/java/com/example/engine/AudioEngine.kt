package com.example.engine

import android.content.Context
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.MediaProbe
import kotlinx.coroutines.flow.Flow
import java.io.File

interface AudioEngine {
    val id: String
    fun canHandle(spec: JobSpec, probe: MediaProbe): Boolean
    fun run(context: Context, spec: JobSpec, probe: MediaProbe, tempFile: File): Flow<EngineEvent>
}
