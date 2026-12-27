package com.example.data

enum class StageLevel(val label: String) {
    PRIMARY("الابتدائية"),
    INTERMEDIATE("المتوسطة"),
    PREPARATORY_SCI("الإعدادية - العلمي"),
    PREPARATORY_LIT("الإعدادية - الأدبي"),
    VOCATIONAL("التعليم المهني")
}

data class CurriculumSubject(
    val id: String,
    val name: String,
    val emoji: String,
    val accentColorHex: Long,
    val sampleTopics: List<String>
)

data class CurriculumStage(
    val id: String,
    val name: String,
    val level: StageLevel,
    val isMinisterial: Boolean = false,
    val subjects: List<CurriculumSubject>
)

object IraqiCurriculumCatalog {

    private fun primaryEarlySubjects(): List<CurriculumSubject> = listOf(
        CurriculumSubject(
            "islamic", "التربية الإسلامية", "🕌", 0xFF0F5C4E,
            listOf("السور القصيرة وحفظها", "آداب المسلم والنظافة", "بر الوالدين والصدق", "قصة نبوية مبسطة")
        ),
        CurriculumSubject(
            "arabic", "القراءة العربية", "📖", 0xFF1D6A8A,
            listOf("الحروف والحركات والمدود", "قراءة الدروس اليومية", "الإملاء المنظور والمسموع", "المفرد والجمع والمثنى")
        ),
        CurriculumSubject(
            "english", "اللغة الإنجليزية", "🔤", 0xFF51468E,
            listOf("Unit 1: Hello & Alphabet", "Unit 2: Numbers & Colors", "Unit 3: Family & School", "Daily Words & Sentences")
        ),
        CurriculumSubject(
            "math", "الرياضيات", "📐", 0xFF9A6814,
            listOf("الأعداد والمقارنة", "الجمع والطرح", "جدول الضرب والقسمة", "الأشكال الهندسية والقياس")
        ),
        CurriculumSubject(
            "science", "العلوم", "🔬", 0xFF1E7E6C,
            listOf("الكائنات الحية وبيئتها", "أجزاء النبات والحيوان", "حواس الإنسان وصحته", "المادة وحالاتها")
        )
    )

    private fun primaryUpperSubjects(): List<CurriculumSubject> = listOf(
        CurriculumSubject(
            "islamic", "التربية الإسلامية", "🕌", 0xFF0F5C4E,
            listOf("أحكام التلاوة والتجويد (الإظهار والإدغام)", "سورة قرآنية ومعاني الكلمات", "الحديث النبوي الشريف والشرح", "العقائد الإسلامية والسيرة النبوية", "العبادات والتهذيب والأخلاق")
        ),
        CurriculumSubject(
            "arabic", "اللغة العربية والقواعد", "📖", 0xFF1D6A8A,
            listOf("النكرة والمعرفة", "العلم والمعرف بأل والمعرف بالإضافة", "المبتدأ والخبر", "كان وأخواتها", "إن وأخواتها", "الفاعل والمفعول به ونائب الفاعل", "الأفعال الخمسة والمثنى والجمع", "النصوص والمحفوظات والإنشاء")
        ),
        CurriculumSubject(
            "english", "اللغة الإنجليزية", "🔤", 0xFF51468E,
            listOf("Unit 1: Family & Jobs", "Unit 2: Materials & Shopping", "Unit 3: Health & Internet", "Unit 4: Revision", "Unit 5: Past, Present & Future", "Unit 6: Cooking & Safety", "Grammar & Vocabulary")
        ),
        CurriculumSubject(
            "math", "الرياضيات", "📐", 0xFF9A6814,
            listOf("الأعداد الصحيحة والعمليات عليها", "ترتيب العمليات والعبارات الجبرية", "المعادلات ذات الخطوة الواحدة", "الكسور الاعتيادية والعشرية", "النسبة والتناسب ومقياس الرسم", "الزوايا والدائرة والمحيط والمساحة", "الإحصاء والبيانات")
        ),
        CurriculumSubject(
            "science", "العلوم", "🔬", 0xFF1E7E6C,
            listOf("التكاثر الطبيعي والاصطناعي في النباتات", "جسم الإنسان وصحته (الأجهزة)", "الذرة والعناصر والمركبات", "التفاعل الكيميائي", "القوة والطاقة الكهربائية", "المرايا والعدسات والأرض والكون")
        ),
        CurriculumSubject(
            "social", "الاجتماعيات", "🗺️", 0xFF8A4F2B,
            listOf("وطننا العراق (الموقع والتضاريس)", "المحافظات الشمالية والوسطى", "المحافظات الجنوبية والفرات الأوسط", "حضارة وادي الرافدين", "الوحدة الوطنية والمواطنة والحقوق")
        ),
        CurriculumSubject(
            "moral", "التربية الأخلاقية", "🌟", 0xFF6B5B8D,
            listOf("الصدق والأمانة", "الاحترام والتعاون", "المحافظة على البيئة والممتلكات العامة")
        )
    )

    private fun intermediateSubjects(grade: String): List<CurriculumSubject> = listOf(
        CurriculumSubject(
            "islamic", "التربية الإسلامية", "🕌", 0xFF0F5C4E,
            listOf("أحكام التلاوة والمدود (المد المتصل والمنفصل والبدل)", "القرآن الكريم والتفسير والمعاني", "الأحاديث النبوية الشريفة", "العقائد والتوحيد", "السيرة النبوية والشخصيات", "التهذيب والأخلاق الإسلامية")
        ),
        CurriculumSubject(
            "arabic", "اللغة العربية (القواعد والأدب)", "📖", 0xFF1D6A8A,
            if (grade == "3") {
                listOf("الميزان الصرفي", "أبواب الأفعال الثلاثية ومصادرها", "مصادر الأفعال غير الثلاثية", "اسم الفاعل وعمله", "صيغ المبالغة والصفة المشبهة", "اسم المفعول واسم التفضيل واسم الآلة", "الأدب الحديث ومدرسة الإحياء والشعر العراقي", "الإملاء (همزة الوصل والقطع وعلامات الترقيم)")
            } else {
                listOf("أقسام الكلام والمعرب والمبني", "الأسماء الخمسة والميزان الصرفي", "الفاعل ونائب الفاعل والمفعول به", "المبتدأ والخبر والاستفهام", "النداء والممنوع من الصرف", "المثنى وجمع المذكر والمؤنث السالم", "الأدب والنصوص والإملاء")
            }
        ),
        CurriculumSubject(
            "english", "اللغة الإنجليزية", "🔤", 0xFF51468E,
            listOf("Unit 1: Describing People & At the Mall", "Unit 2: Spare Time & Invitations", "Unit 3: Our World & Conditionals", "Unit 4: Revision & Stories", "Unit 5: Past Simple & Continuous", "Unit 6: Jobs & Relative Clauses", "Unit 7: Countries & Present Perfect", "Literature Focus & Story Time")
        ),
        CurriculumSubject(
            "math", "الرياضيات", "📐", 0xFF9A6814,
            if (grade == "3") {
                listOf("العلاقات والمتباينات في الأعداد الحقيقية", "التطبيقات والمتتابعات", "المقادير الجبرية والتحليل (الفرق بين مربعين والتجربة)", "المعادلات من الدرجة الثانية والقانون العام", "الهندسة والقياس والمثلثات", "النسب المثلثية والإحصاء والاحتمالات")
            } else {
                listOf("الأعداد الصحيحة والنسبية والحقيقية", "القوى والجذور والعبارات الجبرية", "المعادلات والمتباينات", "الهندسة المستوية والتطابق والتشابه", "المساحات والحجوم", "الإحصاء والاحتمالات")
            }
        ),
        CurriculumSubject(
            "physics", "الفيزياء", "⚡", 0xFF235C9A,
            if (grade == "3") {
                listOf("الفصل الأول: الكهربائية الساكنة وقانون كولوم", "الفصل الثاني: المغناطيسية", "الفصل الثالث: التيار الكهربائي وقانون أوم وربط المقاومات", "الفصل الرابع: البطارية والقوة الدافعة الكهربائية", "الفصل الخامس: الطاقة والقدرة الكهربائية", "الفصل السادس: الكهربائية والمغناطيسية", "الفصل السابع: المحولة الكهربائية", "الفصل الثامن: تكنولوجيا مصادر الطاقة")
            } else {
                listOf("القياس والحركة والقوى", "قوانين نيوتن والشغل والطاقة", "الضغط والطفو", "الصوت والضوء والمرايا", "الحرارة وتمدد المواد")
            }
        ),
        CurriculumSubject(
            "chemistry", "الكيمياء", "🧪", 0xFF7B3E7A,
            if (grade == "3") {
                listOf("الفصل الأول: التركيب الذري للمادة والترتيب الإلكتروني", "الفصل الثاني: الزمرة الأولى والثانية (الصوديوم والكالسيوم)", "الفصل الثالث: الزمرة الثالثة (الألمنيوم)", "الفصل الرابع: المحاليل والتعبير عن التركيز", "الفصل الخامس: الزمرة الرابعة (السيليكون)", "الفصل السادس: مدخل في الكيمياء العضوية", "الفصل السابع: الزمرة الخامسة (النتروجين والفسفور)", "الفصل الثامن: الزمرة السادسة (الكبريت) والسابعة (الكلور)")
            } else {
                listOf("المادة والذرة والعناصر والرموز الكيميائية", "الروابط الكيميائية والتفاعلات", "المعادلات الكيميائية وموازنتها", "الحوامض والقواعد والأملاح", "المحاليل والمخاليط")
            }
        ),
        CurriculumSubject(
            "biology", "الأحياء", "🧬", 0xFF1B7F4E,
            if (grade == "3") {
                listOf("بناء جسم الإنسان والأنسجة", "الجهاز الهيكلي", "الجهاز العضلي", "الجهاز الهضمي", "الجهاز الدوراني", "الجهاز التنفسي والإخراج", "الجهاز التناسلي", "الجهاز العصبي وأعضاء الحس والإفراز والمناعة")
            } else {
                listOf("المجهر والخلية والانقسام", "تصنيف الكائنات الحية", "النباتات اللاوعائية والوعائية", "الفقاريات واللافقاريات", "البيئة والتنوع الأحيائي")
            }
        ),
        CurriculumSubject(
            "social", "الاجتماعيات", "🗺️", 0xFF8A4F2B,
            listOf("جغرافية العراق الطبيعية (السطح والمناخ)", "الموارد المائية والنبات الطبيعي", "السكان والزراعة والصناعة والنفط", "تاريخ العراق الحديث والمعاصر", "التربية الوطنية وحقوق الإنسان")
        ),
        CurriculumSubject(
            "computer", "الحاسوب", "💻", 0xFF2D6B73,
            listOf("مكونات الحاسوب وأنظمة التشغيل", "الخوارزميات والمخططات الانسيابية", "الإنترنت والأمان الرقمي", "برامج المكتب والعروض التقديمية")
        ),
        CurriculumSubject(
            "french", "اللغة الفرنسية", "🇫🇷", 0xFF3E568C,
            listOf("القواعد والأفعال الأساسية", "المفردات والحوارات اليومية", "فهم المقروء والترجمة")
        )
    )

    private fun preparatorySciSubjects(grade: String): List<CurriculumSubject> = listOf(
        CurriculumSubject(
            "islamic", "التربية الإسلامية", "🕌", 0xFF0F5C4E,
            listOf("أحكام التلاوة (النون الساكنة والتنوين والمدود)", "سورة البقرة وآل عمران والنساء وآيات الحفظ", "الأحاديث النبوية الشريفة والمعاني", "الأبحاث (التوحيد، حقوق الزوجين، التكافل)", "القصص القرآني والتهذيب والأخلاق")
        ),
        CurriculumSubject(
            "arabic", "اللغة العربية (القواعد والأدب)", "📖", 0xFF1D6A8A,
            if (grade == "6") {
                listOf("أسلوب الاستفهام", "أسلوب النفي", "أسلوب التقديم والتأخير", "أسلوب التوكيد", "أسلوب النداء", "أسلوب المدح والذم", "أسلوب التعجب", "الأدب الحديث: مدرسة الإحياء، المهجر، الشعر الحر، النثر والقصة")
            } else {
                listOf("المبتدأ والخبر وكان وإن وأخواتها", "المفاعيل والحال والتمييز والاستثناء", "التوابع (النعت، العطف، التوكيد، البدل)", "العدد والممنوع من الصرف", "الأدب الجاهلي والإسلامي والعباسي والنصوص")
            }
        ),
        CurriculumSubject(
            "english", "اللغة الإنجليزية", "🔤", 0xFF51468E,
            if (grade == "6") {
                listOf("Unit 1: Health, Past Simple/Continuous & Used to", "Unit 2: Law & Safety, Modals & Causative Verbs", "Unit 3: Careers, If-Clauses & Regret", "Unit 4: Revision & Writing", "Unit 5: Present Perfect & Past Perfect", "Unit 6: Passive Voice", "Unit 7: Future Tenses & Future in the Past", "Literature: The Swing & The Canary")
            } else {
                listOf("Unit 1-4: Tenses, Modals & Reported Speech", "Unit 5-7: Conditionals, Passive & Wishes", "Vocabulary, Spelling & Reading", "Literature Focus")
            }
        ),
        CurriculumSubject(
            "math", "الرياضيات", "📐", 0xFF9A6814,
            if (grade == "6") {
                listOf("الفصل الأول: الأعداد المركبة ومبرهنة ديموافر", "الفصل الثاني: القطوع المخروطية (المكافئ، الناقص، الزائد)", "الفصل الثالث: تطبيقات التفاضل والمعدلات الزمنية ورول والقيمة المتوسطة", "الفصل الرابع: التكامل وتطبيقاته والمساحات والحجوم الدورانية", "الفصل الخامس: المعادلات التفاضلية", "الفصل السادس: الهندسة الفضائية والمبرهنات")
            } else {
                listOf("الدوال واللوغاريتمات والأسس", "المتتابعات والمتسلسلات", "المصفوفات والمحددات", "النهايات والاستمرارية والاشتقاق", "الهندسة التحليلية والقطوع والإحصاء")
            }
        ),
        CurriculumSubject(
            "physics", "الفيزياء", "⚡", 0xFF235C9A,
            if (grade == "6") {
                listOf("الفصل الأول: المتسعات الكهربائية", "الفصل الثاني: الحث الكهرومغناطيسي وفاراداي ولنز", "الفصل الثالث: التيار المتناوب ودوائر RLC", "الفصل الرابع: الموجات الكهرومغناطيسية", "الفصل الخامس: البصريات الفيزيائية (التداخل والحيود)", "الفصل السادس: الفيزياء الحديثة والظاهرة الكهروضوئية", "الفصل السابع: إلكترونيات الحالة الصلبة", "الفصل الثامن: الأطياف الذرية والليزر", "الفصل التاسع: النظرية النسبية", "الفصل العاشر: الفيزياء النووية")
            } else {
                listOf("المتجهات والحركة في بعدين", "قوانين الحركة والزخم والطاقة", "الجاذبية والحركة الدائرية", "الموجات والاهتزازات والصوت", "المجال الكهربائي والمغناطيسي")
            }
        ),
        CurriculumSubject(
            "chemistry", "الكيمياء", "🧪", 0xFF7B3E7A,
            if (grade == "6") {
                listOf("الفصل الأول: الثرموداينمك (هيس وكبس والأنثروبي)", "الفصل الثاني: الاتزان الكيميائي ولو شاتليه", "الفصل الثالث: الاتزان الأيوني وبفر والذوبانية", "الفصل الرابع: الكيمياء الكهربائية ونيرنست وفاراداي", "الفصل الخامس: الكيمياء التناسقية", "الفصل السادس: طرائق التحليل الكيميائي والتسحيح", "الفصل السابع: الكيمياء العضوية (الهاليدات، الكحولات، الألديهايدات)", "الفصل الثامن: الكيمياء الحياتية")
            } else {
                listOf("الكمياء الحرارية والحسابات الكيميائية", "التركيب الذري والروابط", "الغازات وقوانينها", "الحوامض والقواعد والتفاعلات العضوية", "سرعة التفاعل الكيميائي")
            }
        ),
        CurriculumSubject(
            "biology", "الأحياء", "🧬", 0xFF1B7F4E,
            if (grade == "6") {
                listOf("الفصل الأول: الخلية والأنشطة الخلوية والانقسام", "الفصل الثاني: الأنسجة النباتية والحيوانية", "الفصل الثالث: التكاثر في الكائنات الحية", "الفصل الرابع: التكوين الجنيني", "الفصل الخامس: علم الوراثة والوراثة المندلية وما بعد مندل")
            } else {
                listOf("التغذية والهضم في الأحياء", "التنفس وتبادل الغازات", "النقل والدوران", "الإخراج والتوازن الداخلي", "الحركة والاستجابة والتنظيم العصبي")
            }
        ),
        CurriculumSubject(
            "computer", "الحاسوب", "💻", 0xFF2D6B73,
            listOf("البرمجة والخوارزميات", "قواعد البيانات والشبكات", "الأمن السيبراني والمعلوماتية")
        ),
        CurriculumSubject(
            "french", "اللغة الفرنسية", "🇫🇷", 0xFF3E568C,
            listOf("الأزمنة والضمائر والتركيب النحوي", "القطع الاستيعابية والإنشاء", "التمارين الوزارية والمفردات")
        ),
        CurriculumSubject(
            "kurdish", "اللغة الكردية", "🌿", 0xFF2F7A59,
            listOf("الأبجدية والقراءة السليمة", "القواعد والمفردات الأساسية", "النصوص والمحادثة")
        )
    )

    private fun preparatoryLitSubjects(grade: String): List<CurriculumSubject> = listOf(
        CurriculumSubject(
            "islamic", "التربية الإسلامية", "🕌", 0xFF0F5C4E,
            listOf("أحكام التلاوة والمدود", "آيات الحفظ والتفسير والمعاني", "الأحاديث النبوية الشريفة", "الأبحاث والقصص القرآني والتهذيب")
        ),
        CurriculumSubject(
            "arabic", "اللغة العربية (القواعد والأدب والنقد)", "📖", 0xFF1D6A8A,
            listOf("أسلوب الاستفهام والنفي", "أسلوب التقديم والتأخير", "أسلوب التوكيد والنداء والمدح والذم", "النقد الأدبي والمذاهب الأدبية", "الأدب الحديث والشعر الحر والنثر")
        ),
        CurriculumSubject(
            "english", "اللغة الإنجليزية", "🔤", 0xFF51468E,
            listOf("Unit 1-3: Tenses, Modals & Conditionals", "Unit 5-7: Perfect, Passive & Future", "Literature: The Swing & The Canary", "Composition & Comprehension")
        ),
        CurriculumSubject(
            "math_lit", "الرياضيات (أدبي)", "📐", 0xFF9A6814,
            listOf("مبدأ العد والتباديل والتوافيق", "مبرهنة ذات الحدين", "الغايات والاستمرارية", "المشتقات وتطبيقاتها الاقتصادية والهندسية", "التكامل غير المحدد والمحدد")
        ),
        CurriculumSubject(
            "history", "التاريخ الحديث والمعاصر", "🏛️", 0xFF8A4F2B,
            listOf("العراق والوطن العربي في العهد العثماني", "الحركات التحررية واليقظة العربية", "الاحتلال البريطاني وثورة العشرين في العراق", "الحكم الملكي وتأسيس الدولة العراقية الحديثة", "الحركات والانتفاضات الوطنية والعراق المعاصر")
        ),
        CurriculumSubject(
            "geography", "الجغرافية البشرية", "🗺️", 0xFF1E7E6C,
            listOf("جغرافية السكان وتوزيعهم ونموهم", "جغرافية المدن والأرياف", "الجغرافية الزراعية", "الجغرافية الصناعية والتعدين والطاقة", "جغرافية النقل والتجارة")
        ),
        CurriculumSubject(
            "economics", "الاقتصاد", "📊", 0xFF5A527A,
            listOf("المفاهيم الاقتصادية الكلية والمشكلة الاقتصادية", "العرض والطلب وتوازن السوق", "الدخل القومي والناتج القومي", "النقود والمصارف والسياسة النقدية", "المالية العامة والتضخم والبطالة والتجارة الدولية")
        ),
        CurriculumSubject(
            "french", "اللغة الفرنسية", "🇫🇷", 0xFF3E568C,
            listOf("القواعد والتصريفات الأساسية", "القطع الاستيعابية والمفردات")
        ),
        CurriculumSubject(
            "kurdish", "اللغة الكردية", "🌿", 0xFF2F7A59,
            listOf("القراءة والقواعد الأساسية", "المفردات والنصوص")
        )
    )

    private fun vocationalSubjects(): List<CurriculumSubject> = listOf(
        CurriculumSubject(
            "islamic", "التربية الإسلامية", "🕌", 0xFF0F5C4E,
            listOf("أحكام التلاوة", "آيات الحفظ والأحاديث النبوية", "أخلاقيات العمل في الإسلام")
        ),
        CurriculumSubject(
            "arabic", "اللغة العربية", "📖", 0xFF1D6A8A,
            listOf("قواعد اللغة الأساسية", "الأدب والنصوص والإملاء", "التعبير والكتابة الرسمية")
        ),
        CurriculumSubject(
            "english", "اللغة الإنجليزية المهنية", "🔤", 0xFF51468E,
            listOf("Technical Vocabulary", "Grammar & Workplace Reading", "Writing Emails & Reports")
        ),
        CurriculumSubject(
            "math_voc", "الرياضيات والطبيعيات", "📐", 0xFF9A6814,
            listOf("الأسس واللوغاريتمات والمصفوفات", "المشتقات والتكامل التطبيقي", "الفيزياء الكهربائية والميكانيكية التطبيقية")
        ),
        CurriculumSubject(
            "voc_computer", "الحاسوب وتقنية المعلومات", "💻", 0xFF2D6B73,
            listOf("تجميع وصيانة الحاسوب", "الشبكات وأنظمة التشغيل", "تطوير الويب والبرمجة")
        ),
        CurriculumSubject(
            "voc_industrial", "العلوم الصناعية والرسم الصناعي", "⚙️", 0xFF6B5344,
            listOf("الدوائر الكهربائية والإلكترونية", "الرسم الهندسي والصناعي", "السلامة المهنية ومبادئ التشغيل")
        ),
        CurriculumSubject(
            "voc_commerce", "المحاسبة والإدارة التجارية", "💼", 0xFF4A6670,
            listOf("مبادئ المحاسبة والقيود", "إدارة الأعمال والتسويق", "الاقتصاد التجاري والرياضيات المالية")
        )
    )

    val allStages: List<CurriculumStage> = listOf(
        // الابتدائية
        CurriculumStage("pri_1", "الأول الابتدائي", StageLevel.PRIMARY, false, primaryEarlySubjects()),
        CurriculumStage("pri_2", "الثاني الابتدائي", StageLevel.PRIMARY, false, primaryEarlySubjects()),
        CurriculumStage("pri_3", "الثالث الابتدائي", StageLevel.PRIMARY, false, primaryEarlySubjects()),
        CurriculumStage("pri_4", "الرابع الابتدائي", StageLevel.PRIMARY, false, primaryUpperSubjects()),
        CurriculumStage("pri_5", "الخامس الابتدائي", StageLevel.PRIMARY, false, primaryUpperSubjects()),
        CurriculumStage("pri_6", "السادس الابتدائي", StageLevel.PRIMARY, true, primaryUpperSubjects()),
        // المتوسطة
        CurriculumStage("int_1", "الأول المتوسط", StageLevel.INTERMEDIATE, false, intermediateSubjects("1")),
        CurriculumStage("int_2", "الثاني المتوسط", StageLevel.INTERMEDIATE, false, intermediateSubjects("2")),
        CurriculumStage("int_3", "الثالث المتوسط", StageLevel.INTERMEDIATE, true, intermediateSubjects("3")),
        // الإعدادية العلمي
        CurriculumStage("prep_4_sci", "الرابع العلمي", StageLevel.PREPARATORY_SCI, false, preparatorySciSubjects("4")),
        CurriculumStage("prep_5_sci", "الخامس العلمي", StageLevel.PREPARATORY_SCI, false, preparatorySciSubjects("5")),
        CurriculumStage("prep_6_sci", "السادس العلمي", StageLevel.PREPARATORY_SCI, true, preparatorySciSubjects("6")),
        // الإعدادية الأدبي
        CurriculumStage("prep_4_lit", "الرابع الأدبي", StageLevel.PREPARATORY_LIT, false, preparatoryLitSubjects("4")),
        CurriculumStage("prep_5_lit", "الخامس الأدبي", StageLevel.PREPARATORY_LIT, false, preparatoryLitSubjects("5")),
        CurriculumStage("prep_6_lit", "السادس الأدبي", StageLevel.PREPARATORY_LIT, true, preparatoryLitSubjects("6")),
        // المهني
        CurriculumStage("voc_1", "الأول المهني", StageLevel.VOCATIONAL, false, vocationalSubjects()),
        CurriculumStage("voc_2", "الثاني المهني", StageLevel.VOCATIONAL, false, vocationalSubjects()),
        CurriculumStage("voc_3", "الثالث المهني (وزاري)", StageLevel.VOCATIONAL, true, vocationalSubjects())
    )

    fun stageById(stageId: String): CurriculumStage =
        allStages.firstOrNull { it.id == stageId } ?: allStages.first { it.id == "prep_6_sci" }

    fun subjectsByLevel(level: StageLevel): List<CurriculumStage> =
        allStages.filter { it.level == level }
}
