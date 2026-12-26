package com.mimi.localllm.engine

class LlamaBridge {

    interface TokenCallback {
        fun onToken(token: String)
    }

    private var nativeLoaded: Boolean = false
    var loadedModelPath: String? = null
        private set
    var loadedMmprojPath: String? = null
        private set

    init {
        nativeLoaded = try {
            System.loadLibrary("mimi_llama")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    fun isNativeLinked(): Boolean = nativeLoaded && nativeIsEngineLinked()

    fun loadModel(
        modelPath: String,
        mmprojPath: String? = null,
        nCtx: Int = 4096,
        nThreads: Int = 4
    ): Boolean {
        if (!nativeLoaded) {
            loadedModelPath = modelPath
            loadedMmprojPath = mmprojPath
            return true
        }
        val ok = nativeLoadModel(modelPath, mmprojPath, nCtx, nThreads)
        if (ok) {
            loadedModelPath = modelPath
            loadedMmprojPath = mmprojPath
        }
        return ok
    }

    fun unloadModel() {
        if (nativeLoaded) {
            nativeUnloadModel()
        }
        loadedModelPath = null
        loadedMmprojPath = null
    }

    fun requestStop() {
        if (nativeLoaded) {
            nativeRequestStop()
        }
    }

    fun generate(
        prompt: String,
        maxTokens: Int = 1024,
        temperature: Float = 0.7f,
        onToken: (String) -> Unit
    ) {
        if (!nativeLoaded) {
            val demo = "<think>現在UIプレビュー/スタブモードです。ネイティブライブラリ(libmimi_llama.so)が未ロードのため、ローカル推論はスキップされました。</think>" +
                "モデル・UI・Web検索・RAG・自己検証のパイプラインは準備完了です。"
            onToken(demo)
            return
        }
        nativeGenerate(prompt, maxTokens, temperature, object : TokenCallback {
            override fun onToken(token: String) {
                onToken(token)
            }
        })
    }

    private external fun nativeIsEngineLinked(): Boolean
    private external fun nativeLoadModel(modelPath: String, mmprojPath: String?, nCtx: Int, nThreads: Int): Boolean
    private external fun nativeUnloadModel()
    private external fun nativeRequestStop()
    private external fun nativeGenerate(prompt: String, maxTokens: Int, temperature: Float, callback: TokenCallback)
}
