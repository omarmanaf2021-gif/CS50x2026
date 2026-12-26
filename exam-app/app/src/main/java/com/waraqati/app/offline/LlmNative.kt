package com.waraqati.app.offline

/** JNI surface of cpp/exam_llm.cpp */
internal object LlmNative {
    interface Sink { fun onPiece(utf8: ByteArray, probability: Float): Boolean }

    init { System.loadLibrary("examllm") }

    @JvmStatic external fun init(libDir: String)
    @JvmStatic external fun load(model: String, mmproj: String, threads: Int, nCtx: Int, maxImageTokens: Int, fast: Boolean): Long
    @JvmStatic external fun free(handle: Long)
    @JvmStatic external fun cancel(handle: Long)
    @JvmStatic external fun resetCancel(handle: Long)
    @JvmStatic external fun generate(handle: Long, prompt: ByteArray, rgb: ByteArray, w: Int, h: Int, maxTokens: Int, sink: Sink)
}
