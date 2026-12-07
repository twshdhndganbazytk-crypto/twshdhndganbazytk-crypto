package com.example.domain.assistant

import com.example.data.local.entity.AssistantMessageEntity

class GPTResponseEngine(
    private val model: AssistantModel,
    private val memory: AssistantMemory,
    private val tools: AssistantTools
) {

    suspend fun process(userMessage: String, userName: String? = null): AssistantMessageEntity {
        val cleanInput = userMessage.trim()
        memory.recordUserMessageIfPending(cleanInput)

        // 1. دریافت و تحلیل پیام
        val intent = model.detectIntent(cleanInput)

        // 2. دریافت اطلاعات مرتبط از حافظه
        val context = memory.retrieve(cleanInput, userName)

        // 3. تشخیص نیاز به ابزار
        val result = if (intent.requiresTool) {
            tools.execute(
                tool = intent.tool,
                userMessage = cleanInput,
                parametersJson = intent.parametersJson
            )
        } else {
            null
        }

        // 4. ساخت ورودی مدل
        val prompt = AssistantPromptInput(
            question = cleanInput,
            context = context,
            toolResult = result,
            instructions = "پاسخ دقیق، مرتبط، شفاف و به زبان کاربر بده. اطلاعات نامطمئن را قطعی اعلام نکن."
        )

        // 5. تولید پاسخ
        val rawAnswer = model.generate(prompt)

        // 6. بررسی پاسخ
        val validatedAnswer = model.validate(rawAnswer, prompt)

        // 7. ذخیره مکالمه
        return memory.save(
            userMessage = cleanInput,
            answer = validatedAnswer,
            actionTag = result?.takeIf { it.executed }?.actionTag
        )
    }
}
