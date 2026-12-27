package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AiStudyRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class AiStudyRepository {

    private val questionItemSchema = Schema.obj(
        properties = mapOf(
            "format" to Schema.enumeration(
                values = listOf("MULTIPLE_CHOICE", "WRITTEN"),
                description = "Question format: MULTIPLE_CHOICE or WRITTEN"
            ),
            "prompt" to Schema.string(description = "Clear Arabic question in Iraqi curriculum style"),
            "options" to Schema.array(
                items = Schema.string(),
                description = "4 concise Arabic answer choices for MULTIPLE_CHOICE, empty array for WRITTEN"
            ),
            "correctIndex" to Schema.integer(description = "0-based index of the correct choice for MULTIPLE_CHOICE, or -1 for WRITTEN"),
            "modelAnswer" to Schema.string(description = "Accurate textbook model answer in Arabic"),
            "hint" to Schema.string(description = "Short helpful hint in Arabic without giving away the answer")
        )
    )

    private val scannedPageSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Concise title of the photographed lesson or page"),
            "detectedSubject" to Schema.string(description = "Arabic name of the Iraqi school subject detected"),
            "extractedText" to Schema.string(description = "Faithful transcription of the main Arabic/English text from the page"),
            "summaryBullets" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 crisp study summary bullet points in Arabic"
            ),
            "suggestedTasks" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 actionable study tasks based on the page (e.g., احفظ تعاريف الدرس)"
            ),
            "questions" to Schema.array(
                items = questionItemSchema,
                description = "5 quiz questions strictly based on the photographed page (mix of MULTIPLE_CHOICE and WRITTEN)"
            )
        )
    )

    private val parsedHomeworkSchema = Schema.obj(
        properties = mapOf(
            "listGroup" to Schema.string(description = "Short Arabic group title for this batch of homework, e.g. واجبات اليوم"),
            "tasks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Concise action-oriented Arabic task title"),
                        "subject" to Schema.string(description = "Iraqi school subject name"),
                        "details" to Schema.string(description = "Page numbers, exercises, or extra notes"),
                        "taskType" to Schema.enumeration(
                            values = listOf("LESSON", "HOMEWORK", "REVIEW", "EXAM"),
                            description = "Category of task"
                        ),
                        "priority" to Schema.enumeration(
                            values = listOf("LOW", "MEDIUM", "HIGH"),
                            description = "Priority level"
                        ),
                        "dueLabel" to Schema.string(description = "Short Arabic due label like اليوم or غداً or هذا الأسبوع")
                    )
                ),
                description = "Organized list of study tasks extracted from the student message"
            )
        )
    )

    private val curriculumQuizSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = questionItemSchema,
                description = "Ordered list of Iraqi curriculum exam questions"
            )
        )
    )

    private val gradeAnswerSchema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.enumeration(
                values = listOf("CORRECT", "PARTIAL", "WRONG"),
                description = "CORRECT if student understands the core meaning even in Iraqi dialect or non-literal wording; PARTIAL if core idea is partially there; WRONG only if conceptually incorrect"
            ),
            "scorePercent" to Schema.integer(description = "Score from 0 to 100 based on conceptual understanding"),
            "feedback" to Schema.string(description = "Warm encouraging Arabic/Iraqi-friendly explanation praising what they understood and clarifying any missing point"),
            "correctedAnswer" to Schema.string(description = "Clean textbook model answer in Arabic"),
            "understoodPoints" to Schema.array(
                items = Schema.string(),
                description = "Short bullet list of ideas the student got right conceptually"
            ),
            "missingPoints" to Schema.array(
                items = Schema.string(),
                description = "Short bullet list of key details still missing for a full ministerial mark, empty if CORRECT"
            )
        )
    )

    private val lessonSummarySchema = Schema.obj(
        properties = mapOf(
            "overview" to Schema.string(description = "Concise 2-3 sentence easy Arabic overview of the lesson"),
            "keyPoints" to Schema.array(
                items = Schema.string(),
                description = "5 to 8 well-ordered crisp study bullet points covering the full preparation"
            ),
            "definitionsAndReasons" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "term" to Schema.string(description = "Important definition, تعليل (why question), or concept title"),
                        "explanation" to Schema.string(description = "Clear accurate answer/explanation in Iraqi curriculum wording")
                    )
                ),
                description = "3 to 6 essential ministerial-style definitions or تعاليل"
            ),
            "rulesOrFormulas" to Schema.array(
                items = Schema.string(),
                description = "Important formulas, grammar rules, chemical equations, or dates (empty array if none)"
            ),
            "examTip" to Schema.string(description = "One clever memorization or ministerial exam tip in friendly Arabic")
        )
    )

    private val tutorSystemInstruction = content {
        text(
            "أنت مدرّس عراقي ذكي وودود خبير في جميع المناهج العراقية الصادرة عن وزارة التربية العراقية " +
                "(الابتدائية من الأول للسادس، المتوسطة، الإعدادية العلمي والأدبي، والتعليم المهني). " +
                "عند تلخيص التحضير، اكتب ملخصاً منظماً وسهل الحفظ ومطابقاً للمنهج العراقي. " +
                "وعند تصحيح إجابة الطالب، صحّح على أساس (الفهم والمعنى العلمي) وليس الحفظ الحرفي! " +
                "افهم اللهجة العراقية وأخطاء تحويل الصوت إلى نص البسيطة، واعتبر الجواب صحيحاً إذا وصل الطالب للفكرة الأساسية حتى لو بكلامه الخاص."
        )
    }

    private fun buildJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = tutorSystemInstruction,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryScanModel by lazy {
        buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, scannedPageSchema, 8192)
    }
    private val fallbackScanModel by lazy {
        buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, scannedPageSchema, 8192)
    }

    private val primaryHomeworkModel by lazy {
        buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, parsedHomeworkSchema, 8192)
    }
    private val fallbackHomeworkModel by lazy {
        buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, parsedHomeworkSchema, 8192)
    }

    private val primaryQuizModel by lazy {
        buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, curriculumQuizSchema, 8192)
    }
    private val fallbackQuizModel by lazy {
        buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, curriculumQuizSchema, 8192)
    }

    private val primaryGradeModel by lazy {
        buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, gradeAnswerSchema, 4096)
    }
    private val fallbackGradeModel by lazy {
        buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, gradeAnswerSchema, 4096)
    }

    private val primarySummaryModel by lazy {
        buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, lessonSummarySchema, 8192)
    }
    private val fallbackSummaryModel by lazy {
        buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, lessonSummarySchema, 8192)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun streamJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content
    ): String {
        suspend fun runStream(model: GenerativeModel): String {
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            return buffer.toString()
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { runStream(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { runStream(fallback) }
    }

    suspend fun analyzeMalzamaPage(
        bitmap: Bitmap,
        stageName: String,
        selectedSubject: String
    ): Result<ScannedPageAnalysis> {
        return try {
            val prompt = content {
                image(bitmap)
                text(
                    "هذه صورة من ملزمة أو كتاب طالب عراقي. المرحلة: $stageName. المادة المختارة: $selectedSubject.\n" +
                        "1. استخرج النص الرئيسي الموجود في الصفحة بدقة.\n" +
                        "2. اكتب عنواناً مختصراً للموضوع وملخصاً من 3 إلى 5 نقاط مهمة.\n" +
                        "3. اقترح 2 إلى 4 مهام دراسية قصيرة من الصفحة (مثل حفظ تعريف أو حل تمرين).\n" +
                        "4. أنشئ 5 أسئلة اختبار متنوعة مبنية حرفياً على محتوى هذه الصفحة (3 أسئلة MULTIPLE_CHOICE بأربعة اختيارات و 2 أسئلة WRITTEN للإجابة الكتابية مثل عرف أو علل أو أجب).\n" +
                        "إذا كانت الصورة غير واضحة فاكتب ذلك داخل extractedText بأسلوب لطيف واقترح إعادة التصوير بإضاءة أفضل."
                )
            }
            val jsonText = streamJsonWithFallback(primaryScanModel, fallbackScanModel, prompt)
            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("لم يرجع الذكاء الاصطناعي نتيجة، يرجى إعادة المحاولة."))
            }
            val obj = JSONObject(jsonText)
            val summary = obj.optJSONArray("summaryBullets").toStringList()
            val tasks = obj.optJSONArray("suggestedTasks").toStringList()
            val questions = parseQuestionsArray(obj.optJSONArray("questions"))
            if (questions.isEmpty()) {
                return Result.failure(IllegalStateException("تعذر استخراج أسئلة كافية من الصورة. جرّب صورة أوضح للصفحة."))
            }
            Result.success(
                ScannedPageAnalysis(
                    title = obj.optString("title", "درس من الملزمة").ifBlank { "درس من الملزمة" },
                    detectedSubject = obj.optString("detectedSubject", selectedSubject).ifBlank { selectedSubject },
                    extractedText = obj.optString("extractedText", ""),
                    summaryBullets = summary,
                    suggestedTasks = tasks,
                    questions = questions
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Page analysis timed out", e)
            Result.failure(IllegalStateException("استغرق تحليل الصورة وقتاً أطول من المتوقع. حاول مرة أخرى."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to analyze malzama page", e)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun parseHomeworkToTasks(
        rawText: String,
        stageName: String,
        defaultSubject: String
    ): Result<List<ParsedTaskDraft>> {
        return try {
            val prompt = content {
                text(
                    "قام طالب عراقي (المرحلة: $stageName) بنسخ ولصق هذا النص الذي يحتوي على دروسه أو واجباته:\n" +
                        "\"\"\"\n${rawText.trim()}\n\"\"\"\n" +
                        "رتب هذا النص على شكل قائمة مهام واضحة ومنفصلة، كل واجب أو درس في مهمة مستقلة.\n" +
                        "حدد المادة لكل مهمة (وإذا لم تُذكر استخدم '$defaultSubject')، واذكر رقم الصفحة أو التمارين داخل details، " +
                        "واختر taskType المناسب (HOMEWORK للواجبات والحل، LESSON للدراسة والتحضير، REVIEW للمراجعة، EXAM للامتحان)، " +
                        "واختر priority و dueLabel بالعربية (مثل اليوم أو غداً)."
                )
            }
            val jsonText = streamJsonWithFallback(primaryHomeworkModel, fallbackHomeworkModel, prompt)
            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("لم يرجع الذكاء الاصطناعي قائمة مهام."))
            }
            val obj = JSONObject(jsonText)
            val listGroup = obj.optString("listGroup", "واجباتي المرتبة").ifBlank { "واجباتي المرتبة" }
            val arr = obj.optJSONArray("tasks") ?: JSONArray()
            val drafts = mutableListOf<ParsedTaskDraft>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val title = item.optString("title", "").trim()
                if (title.isEmpty()) continue
                drafts.add(
                    ParsedTaskDraft(
                        title = title,
                        subject = item.optString("subject", defaultSubject).ifBlank { defaultSubject },
                        details = item.optString("details", ""),
                        taskType = TaskType.safeFrom(item.optString("taskType")),
                        priority = TaskPriority.safeFrom(item.optString("priority")),
                        dueLabel = item.optString("dueLabel", "اليوم"),
                        listGroup = listGroup
                    )
                )
            }
            if (drafts.isEmpty()) {
                return Result.failure(IllegalStateException("لم أتمكن من استخراج مهام من هذا النص. جرّب كتابة الواجبات بوضوح أكثر."))
            }
            Result.success(drafts)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Homework parsing timed out", e)
            Result.failure(IllegalStateException("انتهت مهلة ترتيب الواجبات، يرجى المحاولة مرة أخرى."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse homework text", e)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun generateCurriculumQuiz(
        stageName: String,
        subject: String,
        topic: String,
        questionCount: Int = 5,
        includeWritten: Boolean = true
    ): Result<List<QuizQuestion>> {
        return try {
            val formatHint = if (includeWritten) {
                "اخلط بين أسئلة اختيارات متعددة (MULTIPLE_CHOICE) وأسئلة كتابية على نمط الامتحانات الوزارية العراقية (WRITTEN مثل: عرف، علل، وضح، ما الفرق)."
            } else {
                "اجعل جميع الأسئلة بصيغة اختيارات متعددة (MULTIPLE_CHOICE) بأربعة خيارات دقيقة."
            }
            val prompt = content {
                text(
                    "أنشئ اختباراً احترافياً من $questionCount أسئلة وفق المنهج العراقي الرسمي.\n" +
                        "المرحلة الدراسية: $stageName\n" +
                        "المادة: $subject\n" +
                        "الموضوع/الفصل: $topic\n" +
                        "$formatHint\n" +
                        "تأكد أن تكون الأسئلة مناسبة لمستوى الطالب العراقي وأن تكون الإجابة النموذجية دقيقة وواضحة."
                )
            }
            val jsonText = streamJsonWithFallback(primaryQuizModel, fallbackQuizModel, prompt)
            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("لم يرجع الذكاء الاصطناعي أسئلة الاختبار."))
            }
            val obj = JSONObject(jsonText)
            val questions = parseQuestionsArray(obj.optJSONArray("questions"))
            if (questions.isEmpty()) {
                return Result.failure(IllegalStateException("تعذر توليد الأسئلة، يرجى المحاولة مرة أخرى."))
            }
            Result.success(questions)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Quiz generation timed out", e)
            Result.failure(IllegalStateException("انتهت مهلة تحضير الاختبار، يرجى المحاولة مجدداً."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate quiz", e)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun summarizeLesson(
        stageName: String,
        subject: String,
        topic: String,
        extraNotes: String = ""
    ): Result<LessonSummary> {
        return try {
            val notesBlock = if (extraNotes.isNotBlank()) {
                "\nتفاصيل إضافية كتبها الطالب حول تحضيره: ${extraNotes.trim()}"
            } else {
                ""
            }
            val prompt = content {
                text(
                    "لخّص هذا التحضير بشكل واضح وسهل الحفظ ومطابق للمنهج العراقي الرسمي:\n" +
                        "المرحلة الدراسية: $stageName\n" +
                        "المادة: $subject\n" +
                        "التحضير / الموضوع: $topic$notesBlock\n\n" +
                        "المطلوب:\n" +
                        "1. overview: فكرة الدرس باختصار مشوق (جملتين إلى 3).\n" +
                        "2. keyPoints: أهم النقاط المرتبة التي تغطي كامل التحضير (5-8 نقاط واضحة).\n" +
                        "3. definitionsAndReasons: أهم التعاريف أو التعاليل (علل) المتوقعة وزارياً أو في الامتحان اليومي (3-6).\n" +
                        "4. rulesOrFormulas: القوانين الرياضية/الفيزيائية، أو القواعد النحوية، أو المعادلات، أو التواريخ المهمة (وإن لم توجد اترك القائمة فارغة).\n" +
                        "5. examTip: نصيحة ذكية أو طريقة حفظ سريعة للامتحان."
                )
            }
            val jsonText = streamJsonWithFallback(primarySummaryModel, fallbackSummaryModel, prompt)
            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("لم يرجع الذكاء الاصطناعي ملخص التحضير."))
            }
            val obj = JSONObject(jsonText)
            val termsArr = obj.optJSONArray("definitionsAndReasons") ?: JSONArray()
            val terms = buildList {
                for (i in 0 until termsArr.length()) {
                    val item = termsArr.optJSONObject(i) ?: continue
                    val term = item.optString("term", "").trim()
                    val exp = item.optString("explanation", "").trim()
                    if (term.isNotEmpty() && exp.isNotEmpty()) {
                        add(KeyTermQA(term = term, explanation = exp))
                    }
                }
            }
            Result.success(
                LessonSummary(
                    stageName = stageName,
                    subject = subject,
                    topic = topic,
                    overview = obj.optString("overview", "").ifBlank { "ملخص الدرس جاهز للمراجعة." },
                    keyPoints = obj.optJSONArray("keyPoints").toStringList(),
                    definitionsAndReasons = terms,
                    rulesOrFormulas = obj.optJSONArray("rulesOrFormulas").toStringList(),
                    examTip = obj.optString("examTip", "")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Lesson summary timed out", e)
            Result.failure(IllegalStateException("استغرق تلخيص التحضير وقتاً أطول، حاول مرة أخرى."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to summarize lesson", e)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    suspend fun gradeWrittenAnswer(
        stageName: String,
        subject: String,
        question: String,
        expectedAnswer: String,
        studentAnswer: String
    ): Result<AnswerGradeResult> {
        return try {
            val prompt = content {
                text(
                    "صحّح إجابة الطالب العراقي بذكاء على أساس **الفهم والمعنى** وليس الحفظ الحرفي أبداً:\n" +
                        "المرحلة: $stageName | المادة: $subject\n" +
                        "السؤال: $question\n" +
                        "الإجابة النموذجية المرجعية: $expectedAnswer\n" +
                        "إجابة الطالب (قد تكون مكتوبة باللهجة العراقية الدارجة أو محوّلة من الصوت ففيها أخطاء إملائية بسيطة): $studentAnswer\n\n" +
                        "قواعد التصحيح الذكي:\n" +
                        "- إذا عبّر الطالب عن الفكرة العلمية/الصحيحة بكلامه الخاص أو بلهجة عراقية أو بمرادفات، اعتبره CORRECT (درجة 85-100)!\n" +
                        "- إذا أصاب جزءاً مهماً من الفكرة ونسي شرطاً أو تفصيلاً رئيسياً، اعتبره PARTIAL (درجة 45-84).\n" +
                        "- فقط إذا كانت الفكرة العلمية خاطئة تماماً أو غير متعلقة، اعتبره WRONG (درجة 0-44).\n" +
                        "- تغاضَ تماماً عن الأخطاء الإملائية والتشكيل وتحويل الصوت الخاطئ لحرف أو حرفين.\n" +
                        "- اكتب في understoodPoints الأفكار التي أثبت الطالب فهمها، وفي missingPoints فقط النقاط الناقصة للحصول على الدرجة الكاملة بالوزاري."
                )
            }
            val jsonText = streamJsonWithFallback(primaryGradeModel, fallbackGradeModel, prompt)
            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("تعذر تصحيح الإجابة حالياً."))
            }
            val obj = JSONObject(jsonText)
            val verdict = when (obj.optString("verdict").uppercase()) {
                "CORRECT" -> GradeVerdict.CORRECT
                "PARTIAL" -> GradeVerdict.PARTIAL
                else -> GradeVerdict.WRONG
            }
            Result.success(
                AnswerGradeResult(
                    verdict = verdict,
                    scorePercent = obj.optInt("scorePercent", 0).coerceIn(0, 100),
                    feedback = obj.optString("feedback", "").ifBlank { "تم تصحيح إجابتك حسب فهمك." },
                    correctedAnswer = obj.optString("correctedAnswer", expectedAnswer).ifBlank { expectedAnswer },
                    understoodPoints = obj.optJSONArray("understoodPoints").toStringList(),
                    missingPoints = obj.optJSONArray("missingPoints").toStringList()
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Answer grading timed out", e)
            Result.failure(IllegalStateException("انتهت مهلة تصحيح الإجابة، حاول الإرسال مجدداً."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to grade written answer", e)
            Result.failure(Exception(friendlyErrorMessage(e), e))
        }
    }

    private fun parseQuestionsArray(arr: JSONArray?): List<QuizQuestion> {
        if (arr == null) return emptyList()
        val list = mutableListOf<QuizQuestion>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val prompt = item.optString("prompt", "").trim()
            if (prompt.isEmpty()) continue
            val rawFormat = item.optString("format", "WRITTEN").uppercase()
            val options = item.optJSONArray("options").toStringList().filter { it.isNotBlank() }
            val format = if (rawFormat == "MULTIPLE_CHOICE" && options.size >= 2) {
                QuestionFormat.MULTIPLE_CHOICE
            } else {
                QuestionFormat.WRITTEN
            }
            val correctIdx = if (format == QuestionFormat.MULTIPLE_CHOICE) {
                item.optInt("correctIndex", 0).coerceIn(0, options.lastIndex)
            } else {
                -1
            }
            val modelAnswer = item.optString("modelAnswer", "").ifBlank {
                if (format == QuestionFormat.MULTIPLE_CHOICE && correctIdx in options.indices) {
                    options[correctIdx]
                } else {
                    ""
                }
            }
            list.add(
                QuizQuestion(
                    id = i + 1,
                    format = format,
                    prompt = prompt,
                    options = options,
                    correctIndex = correctIdx,
                    modelAnswer = modelAnswer,
                    hint = item.optString("hint", "")
                )
            )
        }
        return list
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val value = optString(i, "").trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }

    private fun friendlyErrorMessage(e: Exception): String {
        val msg = e.localizedMessage.orEmpty()
        return when {
            msg.contains("403") || msg.contains("app check", ignoreCase = true) ->
                "تعذر التحقق من خدمة الذكاء الاصطناعي حالياً (App Check). تأكد من اتصال الإنترنت وإعدادات التطبيق."
            msg.contains("429") || msg.contains("quota", ignoreCase = true) ->
                "تم الوصول إلى الحد المؤقت للطلبات. انتظر لحظات وحاول مرة أخرى."
            msg.isNotBlank() -> msg
            else -> "حدث خطأ غير متوقع أثناء الاتصال بالذكاء الاصطناعي."
        }
    }
}
