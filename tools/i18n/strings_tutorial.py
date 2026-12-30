S = {}
def t(key, en, fr, es, zh, hi, ar):
    assert key not in S, key
    S[key] = (en, fr, es, zh, hi, ar)

# Tuto de premier lancement (écrans de présentation, avec Passer)
t("tuto_next", "Next", "Suivant", "Siguiente", "下一步", "आगे", "التالي")
t("tuto_prev", "Back", "Précédent", "Anterior", "上一步", "पीछे", "رجوع")
t("tuto_go", "Let's go", "C'est parti", "¡Vamos!", "开始吧", "शुरू करें", "هيا بنا")
t("tuto_section", "Getting started", "Prise en main", "Primeros pasos", "入门", "शुरुआत", "البداية")
t("tuto_replay", "See the tutorial again", "Revoir le tuto", "Ver el tutorial otra vez", "再次查看教程", "ट्यूटोरियल फिर देखें", "مشاهدة الدليل مرة أخرى")
t("tuto_replay_help", "The short presentation shown at first launch.", "La courte présentation du premier lancement.", "La breve presentación del primer inicio.", "首次启动时显示的简短介绍。", "पहली बार खोलने पर दिखने वाला छोटा परिचय।", "العرض القصير الذي يظهر عند أول تشغيل.")

t("tuto_0_title", "Welcome to Prepare Yourself", "Bienvenue dans Prepare Yourself", "Bienvenido a Prepare Yourself", "欢迎使用 Prepare Yourself", "Prepare Yourself में आपका स्वागत है", "مرحبًا بك في Prepare Yourself")
t("tuto_0_body",
  "Movements, not muscles: Prepare Yourself favors compound exercises built around the main movement patterns, rather than isolated muscles.\n\n• Functional: strength that is useful in daily life and sport.\n• Balanced: the whole body in every session, as much pulling as pushing.\n• Varied: more than 350 exercises that rotate from one session to the next.\n• Progressive: each session ramps up, then eases off. No level to pick.\n• Durable: warm-up, cool-down and back-friendly choices.\n• Timed and guided by voice: keep your eyes off the screen.\n• Little equipment: tick what you have, the app does the rest.\n• Respectful: offline, no account, no ads, no data collected, free software (GPL-3.0).\n\nAll 10 principles: Settings > About.",
  "Des mouvements, pas des muscles : Prepare Yourself privilégie les exercices polyarticulaires, organisés autour des grands schémas de mouvement, plutôt que le travail par muscle isolé.\n\n• Fonctionnel : une force utile au quotidien et au sport.\n• Équilibré : tout le corps à chaque séance, autant de tirage que de poussée.\n• Varié : plus de 350 exercices qui tournent d'une séance à l'autre.\n• Progressif : chaque séance monte en intensité, puis redescend. Pas de niveau à choisir.\n• Durable : échauffement, retour au calme et choix qui ménagent le dos.\n• Au temps et guidé à la voix : pas besoin de regarder l'écran.\n• Peu de matériel : cochez ce que vous avez, l'appli fait le reste.\n• Respectueux : hors ligne, sans compte, sans publicité, aucune donnée collectée, logiciel libre (GPL-3.0).\n\nLes 10 principes : Paramètres > À propos.",
  "Movimientos, no músculos: Prepare Yourself prioriza los ejercicios multiarticulares, organizados en torno a los grandes patrones de movimiento, antes que el trabajo de músculos aislados.\n\n• Funcional: una fuerza útil en el día a día y en el deporte.\n• Equilibrado: todo el cuerpo en cada sesión, tanta tracción como empuje.\n• Variado: más de 350 ejercicios que rotan de una sesión a otra.\n• Progresivo: cada sesión sube de intensidad y luego baja. Sin nivel que elegir.\n• Duradero: calentamiento, vuelta a la calma y elecciones que cuidan la espalda.\n• Por tiempo y guiado por voz: sin mirar la pantalla.\n• Poco material: marca lo que tienes, la app hace el resto.\n• Respetuoso: sin conexión, sin cuenta, sin anuncios, sin recopilar datos, software libre (GPL-3.0).\n\nLos 10 principios: Ajustes > Acerca de.",
  "练动作，而不是练单块肌肉：Prepare Yourself 优先选择围绕基本动作模式的多关节复合动作，而不是孤立训练某块肌肉。\n\n• 功能性：练出日常生活和运动中有用的力量。\n• 均衡：每次训练覆盖全身，拉与推同样多。\n• 多样：350 多个动作，每次训练轮换。\n• 渐进：每次训练先逐步加强，再逐步放缓。无需选择难度。\n• 可持续：热身、放松整理，并照顾背部。\n• 按时间进行、语音指导：不用盯着屏幕。\n• 器械少：勾选你有的，其余交给应用。\n• 尊重用户：离线、无需账号、无广告、不收集数据、自由软件（GPL-3.0）。\n\n全部 10 条原则：设置 > 关于。",
  "मांसपेशियाँ नहीं, मूवमेंट: Prepare Yourself अलग-अलग मांसपेशियों के बजाय बुनियादी मूवमेंट पैटर्न पर आधारित कंपाउंड एक्सरसाइज़ को प्राथमिकता देता है।\n\n• फ़ंक्शनल: रोज़मर्रा और खेल में काम आने वाली ताकत।\n• संतुलित: हर सेशन में पूरा शरीर, पुश जितना ही पुल।\n• विविध: 350 से ज़्यादा एक्सरसाइज़, जो हर सेशन में बदलती हैं।\n• क्रमिक: हर सेशन पहले तेज़ होता है, फिर धीमा। लेवल चुनने की ज़रूरत नहीं।\n• टिकाऊ: वार्म-अप, कूल डाउन और पीठ का ध्यान रखने वाले चुनाव।\n• समय पर और आवाज़ से गाइडेड: स्क्रीन देखने की ज़रूरत नहीं।\n• कम उपकरण: जो है वह चुनें, बाकी ऐप करता है।\n• सम्मान: ऑफ़लाइन, न अकाउंट, न विज्ञापन, कोई डेटा नहीं, मुक्त सॉफ़्टवेयर (GPL-3.0)।\n\nसभी 10 सिद्धांत: सेटिंग्स > परिचय।", "حركات لا عضلات: يفضّل Prepare Yourself التمارين المركّبة المبنية حول أنماط الحركة الأساسية، بدل عزل العضلات.\n\n• وظيفي: قوة مفيدة في الحياة اليومية والرياضة.\n• متوازن: الجسم كله في كل حصة، بقدر من السحب يساوي الدفع.\n• متنوع: أكثر من 350 تمرينًا تتناوب من حصة إلى أخرى.\n• متدرّج: تتصاعد كل حصة ثم تهدأ. لا حاجة لاختيار مستوى.\n• مستدام: إحماء وتهدئة واختيارات تحمي الظهر.\n• مؤقَّت وموجَّه بالصوت: لا حاجة للنظر إلى الشاشة.\n• معدات قليلة: حدّد ما لديك، والتطبيق يتولى الباقي.\n• محترم: دون اتصال، بلا حساب، بلا إعلانات، بلا جمع بيانات، برنامج حر (GPL-3.0).\n\nالمبادئ العشرة كلها: الإعدادات > حول.")

t("tuto_1_title", "Ready from the start", "Prêt dès le départ", "Listo desde el principio", "开箱即用", "शुरू से तैयार", "جاهز من البداية")
t("tuto_1_body",
  "Everything is already set: 60 min, bodyweight only, with a strength block. You can start a first session right away, or take one minute to see how it works.",
  "Tout est déjà réglé : 60 min, au poids du corps, avec un bloc force. Vous pouvez lancer une première séance tout de suite, ou prendre une minute pour découvrir l'appli.",
  "Todo está ya configurado: 60 min, con peso corporal y un bloque de fuerza. Puedes empezar una primera sesión ahora mismo o dedicar un minuto a ver cómo funciona.",
  "一切都已设置好：60 分钟、仅自重、含一个力量组。你可以马上开始第一次训练，也可以花一分钟了解它的用法。",
  "सब कुछ पहले से सेट है: 60 मिनट, सिर्फ़ बॉडीवेट, एक स्ट्रेंथ ब्लॉक के साथ। आप अभी पहला सेशन शुरू कर सकते हैं, या एक मिनट में जान सकते हैं कि यह कैसे काम करता है।", "كل شيء مضبوط مسبقًا: 60 د، وزن الجسم فقط، مع مجموعة قوة. يمكنك بدء حصة أولى فورًا، أو أخذ دقيقة لترى كيف يعمل.")

t("tuto_2_title", "Set up your session", "Réglez votre séance", "Configura tu sesión", "设置你的训练", "अपना सेशन सेट करें", "اضبط حصتك")
t("tuto_2_body",
  "On the home screen, pick the day, then tap the session card to customize it, section by section:\n\n• Format\n• Total duration\n• Rhythm: effort, transition, pause\n• Equipment: bodyweight, weights, pull-up bar, straps, band, and the share of each in %\n• Body areas\n• Levels\n• Exercises: exercise choice and strength block\n• Warm-up and cool-down",
  "Sur l'accueil, choisissez le jour, puis touchez la carte de la séance pour la personnaliser, section par section :\n\n• Format\n• Durée totale\n• Rythme : effort, transition, pause\n• Matériel : poids du corps, poids, barre de traction, sangles, élastique, et la part de chacun en %\n• Zones du corps\n• Niveaux\n• Exercices : choix des exercices et bloc force\n• Échauffement et retour au calme",
  "En el inicio, elige el día y toca la tarjeta de la sesión para personalizarla, sección por sección:\n\n• Formato\n• Duración total\n• Ritmo: esfuerzo, transición, pausa\n• Material: peso corporal, pesas, barra de dominadas, correas, banda elástica, y el porcentaje de cada uno\n• Zonas del cuerpo\n• Niveles\n• Ejercicios: elección de ejercicios y bloque de fuerza\n• Calentamiento y vuelta a la calma",
  "在首页选择日期，然后点按训练卡片，逐项自定义：\n\n• 训练形式\n• 总时长\n• 节奏：运动、过渡、休息\n• 器械：自重、哑铃/壶铃、单杠、悬挂带、弹力带，以及各自所占百分比\n• 身体部位\n• 难度\n• 动作：动作选择和力量组\n• 热身和放松",
  "होम स्क्रीन पर दिन चुनें, फिर सेशन कार्ड पर टैप करके उसे हिस्सा-दर-हिस्सा बदलें:\n\n• फ़ॉर्मेट\n• कुल अवधि\n• लय: मेहनत, बदलाव, ब्रेक\n• उपकरण: बॉडीवेट, वज़न, पुल-अप बार, स्ट्रैप्स, बैंड, और हर एक का % हिस्सा\n• शरीर के हिस्से\n• लेवल\n• एक्सरसाइज़: एक्सरसाइज़ का चुनाव और स्ट्रेंथ ब्लॉक\n• वार्म-अप और कूल-डाउन", "في الشاشة الرئيسية، اختر اليوم، ثم اضغط على بطاقة الحصة لتخصيصها، قسمًا قسمًا:\n\n• نوع التمرين\n• المدة الإجمالية\n• الإيقاع: جهد، انتقال، استراحة\n• المعدات: وزن الجسم، الأثقال، العقلة، أحزمة التعليق، الحبل المطاطي، ونصيب كل منها بالنسبة المئوية\n• مناطق الجسم\n• المستويات\n• التمارين: اختيار التمارين ومجموعة القوة\n• الإحماء والتهدئة")

t("tuto_3_title", "Generate, then start", "Générez, puis lancez", "Genera y empieza", "生成，然后开始", "बनाएँ, फिर शुरू करें", "أنشئ ثم ابدأ")
t("tuto_3_body",
  "Generate builds the session: warm-up, strength block, blocks of 4 exercises (upper, lower, core, full body), cool-down. Exercises change from one session to the next.\n\nIn the preview, Change replaces an exercise you don't like. Start launches the timer.",
  "Générer compose la séance : échauffement, bloc force, blocs de 4 exercices (haut, bas, core, full body), retour au calme. Les exercices changent d'une séance à l'autre.\n\nDans l'aperçu, Changer remplace un exercice qui ne vous plaît pas. Démarrer lance le chrono.",
  "Generar crea la sesión: calentamiento, bloque de fuerza, bloques de 4 ejercicios (superior, inferior, core, cuerpo completo), vuelta a la calma. Los ejercicios cambian de una sesión a otra.\n\nEn la vista previa, Cambiar sustituye un ejercicio que no te guste. Empezar pone en marcha el cronómetro.",
  "“生成”会组成整节训练：热身、力量组、每组 4 个动作（上肢、下肢、核心、全身）、放松整理。每次训练的动作都会轮换。\n\n在预览中，“更换”可替换你不喜欢的动作。“开始”启动计时。",
  "बनाएँ से सेशन तैयार होता है: वार्म-अप, स्ट्रेंथ ब्लॉक, 4 एक्सरसाइज़ के ब्लॉक (ऊपरी, निचला, कोर, पूरा शरीर), कूल डाउन। हर सेशन में एक्सरसाइज़ बदलती रहती हैं।\n\nप्रीव्यू में, बदलें से कोई नापसंद एक्सरसाइज़ बदल सकते हैं। शुरू करें से टाइमर चालू होता है।", "يبني زر إنشاء الحصة: إحماء، مجموعة قوة، مجموعات من 4 تمارين (علوي، سفلي، جذع، جسم كامل)، تهدئة. تتغير التمارين من حصة إلى أخرى.\n\nفي المعاينة، يستبدل زر تغيير تمرينًا لا يعجبك. ويشغّل زر ابدأ المؤقت.")

t("tuto_4_title", "Let the voice guide you", "Laissez-vous guider", "Déjate guiar", "跟着语音练", "आवाज़ के साथ चलें", "دع الصوت يرشدك")
t("tuto_4_body",
  "A voice announces each exercise and beeps mark the last 3 seconds. The banner takes the color of the phase:",
  "Une voix annonce chaque exercice et des bips marquent les 3 dernières secondes. Le bandeau prend la couleur de la phase :",
  "Una voz anuncia cada ejercicio y unos pitidos marcan los 3 últimos segundos. La banda toma el color de la fase:",
  "语音会播报每个动作，最后 3 秒有提示音。顶部横幅会随阶段变色：",
  "एक आवाज़ हर एक्सरसाइज़ बताती है और आख़िरी 3 सेकंड बीप से पता चलते हैं। बैनर का रंग चरण के हिसाब से बदलता है:", "يعلن صوت عن كل تمرين وتشير الصفارات إلى آخر 3 ثوانٍ. يأخذ الشريط لون المرحلة:")
t("tuto_4_after",
  "Pause and Skip stay in the notification, even with the screen off. During the session, tap anywhere on the screen to pause, and tap again to resume.",
  "Pause et Passer restent dans la notification, même écran éteint. Pendant la séance, touchez l’écran n’importe où pour mettre en pause, et retouchez pour reprendre.",
  "Pausa y Saltar siguen en la notificación, incluso con la pantalla apagada. Durante la sesión, toca la pantalla en cualquier lugar para pausar y vuelve a tocar para reanudar.",
  "即使锁屏，通知里也可以暂停或跳过。训练中轻触屏幕任意位置即可暂停，再次轻触即可继续。",
  "स्क्रीन बंद होने पर भी नोटिफ़िकेशन में रोकें और छोड़ें मौजूद रहते हैं। सेशन के दौरान, रोकने के लिए स्क्रीन पर कहीं भी टैप करें, और फिर से शुरू करने के लिए दोबारा टैप करें।", "يبقى زرا الإيقاف المؤقت والتخطي في الإشعار، حتى والشاشة مطفأة. أثناء الحصة، اضغط في أي مكان على الشاشة للإيقاف المؤقت، واضغط مرة أخرى للاستئناف.")

t("tuto_5_title", "Your days, your progress", "Vos jours, votre progression", "Tus días, tu progreso", "你的日程，你的进步", "आपके दिन, आपकी प्रगति", "أيامك وتقدّمك")
t("tuto_5_body",
  "Day preferences: save settings for each day of the week; the day's button loads them again.\n\nTracking: history, weeks in a row and statistics.\n\nExercises: the library, with filters and search. Your favorites are offered first.",
  "Préférences du jour : enregistrez des réglages pour chaque jour de la semaine ; le bouton du jour les recharge.\n\nSuivi : historique, semaines d'affilée et statistiques.\n\nExercices : la bibliothèque, avec filtres et recherche. Vos favoris sont proposés en priorité.",
  "Preferencias del día: guarda ajustes para cada día de la semana; el botón del día los vuelve a cargar.\n\nSeguimiento: historial, semanas seguidas y estadísticas.\n\nEjercicios: la biblioteca, con filtros y búsqueda. Tus favoritos se proponen primero.",
  "每日偏好：为一周中的每一天保存设置，点按当天的按钮即可重新载入。\n\n记录：历史、连续周数和统计。\n\n动作：动作库，可筛选和搜索。收藏的动作会优先安排。",
  "दिन की पसंद: हफ़्ते के हर दिन के लिए सेटिंग सेव करें; उस दिन का बटन उन्हें फिर से लोड करता है।\n\nट्रैकिंग: इतिहास, लगातार हफ़्ते और आँकड़े।\n\nएक्सरसाइज़: लाइब्रेरी, फ़िल्टर और खोज के साथ। आपकी पसंदीदा एक्सरसाइज़ पहले आती हैं।", "تفضيلات الأيام: احفظ الإعدادات لكل يوم من أيام الأسبوع؛ ويعيد زر اليوم تحميلها.\n\nالمتابعة: السجل، الأسابيع المتتالية والإحصاءات.\n\nالتمارين: المكتبة، مع المرشّحات والبحث. تُقترح مفضلاتك أولًا.")

t("tuto_6_title", "Your turn", "À vous de jouer", "Te toca", "轮到你了", "अब आपकी बारी", "دورك الآن")
t("tuto_6_body",
  "In Settings (gear icon on the home screen): voice, theme, sounds, multi-week program with deload, backup.\n\nYou can see this tutorial again at any time from Settings.",
  "Dans les Paramètres (roue dentée de l'accueil) : voix, thème, sons, programme sur plusieurs semaines avec deload, sauvegarde.\n\nCe tuto se revoit à tout moment depuis les Paramètres.",
  "En Ajustes (rueda dentada del inicio): voz, tema, sonidos, programa de varias semanas con descarga, copia de seguridad.\n\nPuedes volver a ver este tutorial en cualquier momento desde Ajustes.",
  "在设置（首页的齿轮图标）中：语音、主题、声音、含减量周的多周计划、备份。\n\n你随时可以在设置中再次查看本教程。",
  "सेटिंग्स में (होम स्क्रीन का गियर आइकन): आवाज़, थीम, साउंड, डीलोड वाला कई हफ़्तों का प्रोग्राम, बैकअप।\n\nयह ट्यूटोरियल आप सेटिंग्स से कभी भी फिर देख सकते हैं।", "في الإعدادات (رمز الترس في الشاشة الرئيسية): الصوت، المظهر، الأصوات، برنامج متعدد الأسابيع مع أسبوع تخفيف، النسخ الاحتياطي.\n\nيمكنك مشاهدة هذا الدليل مرة أخرى في أي وقت من الإعدادات.")
