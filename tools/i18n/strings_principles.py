# Principes de l'appli (Paramètres > À propos). Même texte que la section « Principes » du cahier des charges.
S = {}
def t(key, en, fr, es, zh, hi, ar):
    assert key not in S, key
    S[key] = (en, fr, es, zh, hi, ar)

t("set_group_about", "About", "À propos", "Acerca de", "关于", "परिचय", "حول")
t("principles_title", "Principles", "Principes", "Principios", "原则", "सिद्धांत", "المبادئ")
t("principles_help",
  "Movements, not muscles: the 10 principles that guide Prepare Yourself.",
  "Des mouvements, pas des muscles : les 10 principes qui guident Prepare Yourself.",
  "Movimientos, no músculos: los 10 principios que guían Prepare Yourself.",
  "练动作，而不是练单块肌肉：指导 Prepare Yourself 的 10 条原则。",
  "मांसपेशियाँ नहीं, मूवमेंट: Prepare Yourself को दिशा देने वाले 10 सिद्धांत।", "حركات لا عضلات: المبادئ العشرة التي يقوم عليها Prepare Yourself.")
t("principles_read", "Read", "Lire", "Leer", "查看", "पढ़ें", "قراءة")
t("close", "Close", "Fermer", "Cerrar", "关闭", "बंद करें", "إغلاق")
t("principles_intro",
  "Prepare Yourself does not train muscles in isolation. It favors compound, multi-joint exercises built around the fundamental movement patterns.",
  "Prepare Yourself ne propose pas un entraînement par muscle isolé. Il privilégie les exercices polyarticulaires, organisés autour des grands schémas de mouvement.",
  "Prepare Yourself no entrena músculos aislados. Prioriza los ejercicios multiarticulares, organizados en torno a los patrones de movimiento fundamentales.",
  "Prepare Yourself 不做单块肌肉的孤立训练，而是优先选择多关节复合动作，围绕基本动作模式来组织训练。",
  "Prepare Yourself अलग-अलग मांसपेशियों को अलग से ट्रेन नहीं करता। यह कई जोड़ों वाली कंपाउंड एक्सरसाइज़ को प्राथमिकता देता है, जो बुनियादी मूवमेंट पैटर्न पर आधारित हैं।", "لا يدرّب Prepare Yourself العضلات بمعزل عن بعضها. بل يفضّل التمارين المركّبة متعددة المفاصل المبنية حول أنماط الحركة الأساسية.")

P = [
 ("Movements, not muscles", "Des mouvements, pas des muscles", "Movimientos, no músculos", "练动作，不练单块肌肉", "मांसपेशियाँ नहीं, मूवमेंट",
  "Squat, hip hinge, lunge, push, pull, carry and core come first. Isolation stays marginal (a few useful shoulder, forearm or hip exercises) and never enters the Movement Pattern format.",
  "Squat, charnière de hanche, fente, poussée, tirage, porté et core d'abord. L'isolation reste marginale (quelques exercices utiles d'épaules, d'avant-bras ou de bassin) et n'entre jamais dans le format Movement Pattern.",
  "Sentadilla, bisagra de cadera, zancada, empuje, tracción, acarreo y core primero. El aislamiento es marginal (algunos ejercicios útiles de hombros, antebrazos o cadera) y nunca entra en el formato Movement Pattern.",
  "深蹲、髋铰链、弓步、推、拉、负重行走和核心优先。孤立动作只占很小比例（少量有用的肩部、前臂或髋部练习），且从不进入 Movement Pattern 形式。",
  "स्क्वाट, हिप हिंज, लंज, पुश, पुल, कैरी और कोर पहले। आइसोलेशन बहुत कम (कंधे, कलाई या कूल्हे की कुछ उपयोगी एक्सरसाइज़) और Movement Pattern फ़ॉर्मेट में कभी नहीं।"),
 ("Functional training", "Un entraînement fonctionnel", "Entrenamiento funcional", "功能性训练", "फ़ंक्शनल ट्रेनिंग",
  "Build strength that is useful in daily life and sport: standing, single-leg and single-arm work, all three planes of motion, core stability and anti-rotation rather than looks.",
  "Gagner une force utile au quotidien et au sport : travail debout, sur une jambe ou un bras, dans les 3 plans de mouvement, gainage et anti-rotation plutôt qu'esthétique.",
  "Ganar una fuerza útil en el día a día y en el deporte: trabajo de pie, a una pierna o un brazo, en los 3 planos de movimiento, estabilidad del core y antirrotación antes que estética.",
  "练出日常生活和运动中真正有用的力量：站姿、单腿和单臂训练，覆盖三个运动平面，注重核心稳定和抗旋转，而非外形。",
  "रोज़मर्रा और खेल में काम आने वाली ताकत: खड़े होकर, एक पैर या एक हाथ से, गति के तीनों प्लेन में, कोर स्थिरता और एंटी-रोटेशन, दिखावे से ज़्यादा।"),
 ("Whole body, balanced", "Tout le corps, équilibré", "Todo el cuerpo, equilibrado", "全身均衡", "पूरा शरीर, संतुलित",
  "Every workout covers upper body, lower body, core and full body, or the 9 movement patterns, with as much pulling as pushing.",
  "Chaque séance couvre haut du corps, bas du corps, gainage et full body, ou les 9 schémas de mouvement, avec autant de tirage que de poussée.",
  "Cada sesión cubre tren superior, tren inferior, core y cuerpo completo, o los 9 patrones de movimiento, con tanta tracción como empuje.",
  "每次训练都覆盖上肢、下肢、核心和全身，或 9 种动作模式，拉与推同样多。",
  "हर सेशन में ऊपरी शरीर, निचला शरीर, कोर और पूरा शरीर, या 9 मूवमेंट पैटर्न, और पुश जितना ही पुल।"),
 ("Variety without improvising", "Varier sans improviser", "Variar sin improvisar", "多样而不随意", "विविधता, पर नियम के साथ",
  "Exercises from your previous workout in the same format are set aside, favorites aside: each workout is new, but always built by the same rules.",
  "Les exercices de la séance précédente du même format sont écartés, sauf les favoris : chaque séance est nouvelle, mais toujours construite selon les mêmes règles.",
  "Los ejercicios de la sesión anterior del mismo formato se apartan, salvo los favoritos: cada sesión es nueva, pero siempre construida con las mismas reglas.",
  "上一次同一形式训练做过的动作会被避开（收藏除外）：每次训练都是新的，但始终按同样的规则构建。",
  "उसी फ़ॉर्मेट के पिछले सेशन की एक्सरसाइज़ अलग रखी जाती हैं, पसंदीदा को छोड़कर: हर सेशन नया, पर हमेशा उन्हीं नियमों से बना।"),
 ("Step-by-step progress", "Progresser par paliers", "Progresar por etapas", "循序渐进", "कदम-दर-कदम प्रगति",
  "Levels 1 to 4 in a pyramid, an optional program with a deload week, a Too hard button: intensity rises and falls within the workout and the cycle, with no level to pick.",
  "Niveaux 1 à 4 en pyramide, programme facultatif avec semaine de deload, bouton Trop dur : l'intensité monte et descend dans la séance et dans le cycle, sans niveau à choisir.",
  "Niveles 1 a 4 en pirámide, programa opcional con semana de descarga, botón Demasiado difícil: la intensidad sube y baja en la sesión y en el ciclo, sin nivel que elegir.",
  "1 到 4 级金字塔式难度、带减量周的可选计划、“太难”按钮：强度在一次训练和整个周期中起伏，无需选择难度。",
  "लेवल 1 से 4 पिरामिड में, डीलोड हफ़्ते वाला वैकल्पिक प्रोग्राम, बहुत कठिन बटन: तीव्रता सेशन और साइकिल में ऊपर-नीचे होती है, लेवल चुनने की ज़रूरत नहीं।"),
 ("Train for the long run", "S'entraîner longtemps", "Entrenar a largo plazo", "长期坚持", "लंबे समय तक ट्रेनिंग",
  "Built-in warm-up and cool-down, a Mobility format, back-unfriendly moves (sit-ups, crunches) removed: consistency beats exhaustion.",
  "Échauffement et retour au calme intégrés, format Mobilité, mouvements défavorables au dos (sit-ups, crunchs) retirés : la régularité prime sur l'épuisement.",
  "Calentamiento y vuelta a la calma integrados, formato Movilidad, movimientos poco recomendables para la espalda (sit-ups, crunches) retirados: la constancia antes que el agotamiento.",
  "内置热身和放松整理、灵活性形式，去掉了对背部不友好的动作（仰卧起坐、卷腹）：坚持比力竭更重要。",
  "वार्म-अप और कूल डाउन शामिल, मोबिलिटी फ़ॉर्मेट, पीठ के लिए ठीक न रहने वाली एक्सरसाइज़ (सिट-अप, क्रंच) हटाई गईं: थकने से ज़्यादा नियमितता ज़रूरी।"),
 ("Time leads", "Le temps commande", "El tiempo manda", "以时间为准", "समय तय करता है",
  "Pick a duration and the app fills it. Everything is timed (except For Time), guided by voice and beeps, no need to look at the screen.",
  "Vous choisissez une durée, l'appli remplit la séance. Tout est au temps (sauf For Time), guidé à la voix et aux bips, sans regarder l'écran.",
  "Eliges una duración y la app llena la sesión. Todo va por tiempo (salvo For Time), guiado por voz y pitidos, sin mirar la pantalla.",
  "选好时长，应用自动填满训练。一切按时间进行（For Time 除外），由语音和提示音引导，无需看屏幕。",
  "अवधि चुनें, ऐप सेशन भर देता है। सब कुछ समय पर (For Time को छोड़कर), आवाज़ और बीप से गाइडेड, स्क्रीन देखने की ज़रूरत नहीं।"),
 ("Little equipment, many combinations", "Peu de matériel, beaucoup de combinaisons", "Poco material, muchas combinaciones", "器械少，组合多", "कम उपकरण, ढेरों संयोजन",
  "Bodyweight, dumbbells and kettlebell, suspension straps, resistance band, pull-up bar: tick what you have, set the shares, and the app fills any gap.",
  "Poids du corps, haltères et kettlebell, sangles de suspension, élastique, barre de traction : cochez ce que vous avez, réglez les parts, l'appli complète si un matériel manque.",
  "Peso corporal, mancuernas y kettlebell, correas de suspensión, banda elástica, barra de dominadas: marca lo que tienes, ajusta las proporciones y la app completa si falta algo.",
  "自重、哑铃和壶铃、悬挂带、弹力带、引体向上杆：勾选你有的器械，设置比例，缺少时应用会自动补足。",
  "बॉडीवेट, डम्बल और केटलबेल, सस्पेंशन स्ट्रैप, रेज़िस्टेंस बैंड, पुल-अप बार: जो है वह चुनें, हिस्सा तय करें, कमी हो तो ऐप पूरा करता है।"),
 ("Quick to start", "Simple à lancer", "Fácil de empezar", "上手简单", "शुरू करना आसान",
  "Ready-made base settings for each format, preferences saved per day: tick, Generate, Start.",
  "Réglages de base prêts pour chaque format, préférences par jour : cocher, Générer, Démarrer.",
  "Ajustes base listos para cada formato, preferencias por día: marcar, Generar, Empezar.",
  "每种形式都有现成的基础设置，可按天保存偏好：勾选、生成、开始。",
  "हर फ़ॉर्मेट के लिए तैयार बेस सेटिंग, हर दिन की पसंद सेव: चुनें, जनरेट करें, शुरू करें।"),
 ("Respect for the user", "Respect de l'utilisateur", "Respeto al usuario", "尊重用户", "उपयोगकर्ता का सम्मान",
  "Fully offline, no account, no ads, no data collection, free software (GPL-3.0).",
  "100 % hors ligne, sans compte, sans publicité, sans collecte de données, logiciel libre (GPL-3.0).",
  "100 % sin conexión, sin cuenta, sin anuncios, sin recopilación de datos, software libre (GPL-3.0).",
  "完全离线，无需账号，无广告，不收集数据，自由软件（GPL-3.0）。",
  "पूरी तरह ऑफ़लाइन, न अकाउंट, न विज्ञापन, न डेटा संग्रह, मुक्त सॉफ़्टवेयर (GPL-3.0)।"),
]
# Arabe : (titre, texte) de chaque principe, dans le même ordre que P.
PA = [
    ('حركات لا عضلات', 'القرفصاء، وانثناء الورك، والطعن، والدفع، والسحب، والحمل، والجذع أولًا. يبقى العزل هامشيًا (بعض تمارين الكتف أو الساعد أو الورك المفيدة) ولا يدخل أبدًا في نوع Movement Pattern.'),
    ('تدريب وظيفي', 'بناء قوة مفيدة في الحياة اليومية والرياضة: العمل وقوفًا، بساق واحدة وذراع واحدة، في مستويات الحركة الثلاثة، وثبات الجذع ومقاومة الدوران بدل المظهر.'),
    ('الجسم كله، بتوازن', 'تغطي كل حصة الجزء العلوي والسفلي والجذع والجسم كاملًا، أو أنماط الحركة التسعة، بقدر من السحب يساوي الدفع.'),
    ('تنوع دون ارتجال', 'تُستبعد تمارين الحصة السابقة من النمط نفسه، باستثناء المفضلة: كل حصة جديدة، لكنها تُبنى دائمًا وفق القواعد نفسها.'),
    ('تقدّم خطوة بخطوة', 'مستويات من 1 إلى 4 على شكل هرم، وبرنامج اختياري مع أسبوع تخفيف، وزر صعب جدًا: ترتفع الشدة وتنخفض داخل الحصة وخلال الدورة، دون اختيار مستوى.'),
    ('التدريب على المدى الطويل', 'إحماء وتهدئة مدمجان، ونوع الحركية، وحذف الحركات المؤذية للظهر (تمارين البطن التقليدية): الانتظام أهم من الإنهاك.'),
    ('الوقت هو الأساس', 'اختر مدة ويملؤها التطبيق. كل شيء مؤقَّت (ما عدا For Time)، وموجَّه بالصوت والصفارات، دون حاجة للنظر إلى الشاشة.'),
    ('معدات قليلة، تركيبات كثيرة', 'وزن الجسم، الدمبل والكيتلبل، أحزمة التعليق، الحبل المطاطي، العقلة: حدّد ما لديك، واضبط النسب، ويسدّ التطبيق أي نقص.'),
    ('بدء سريع', 'إعدادات أساسية جاهزة لكل نوع، وتفضيلات محفوظة لكل يوم: حدّد، أنشئ، ابدأ.'),
    ('احترام المستخدم', 'دون اتصال تمامًا، بلا حساب، بلا إعلانات، بلا جمع بيانات، برنامج حر (GPL-3.0).'),
]
for i, (p, a) in enumerate(zip(P, PA), 1):
    t(f"principle_{i}_title", *p[:5], a[0])
    t(f"principle_{i}_body", *p[5:], a[1])
t("donate_title", "Support Prepare Yourself", "Soutenir Prepare Yourself", "Apoyar Prepare Yourself", "支持 Prepare Yourself", "Prepare Yourself का समर्थन करें", "ادعم Prepare Yourself")
t("donate_help", "Prepare Yourself is free, with no ads and no trackers. If you enjoy it, you can support its development with a donation.", "Prepare Yourself est gratuit, sans publicité ni traqueur. Si l'appli vous plaît, vous pouvez soutenir son développement par un don.", "Prepare Yourself es gratuito, sin anuncios ni rastreadores. Si te gusta, puedes apoyar su desarrollo con una donación.", "Prepare Yourself 免费，无广告，无跟踪。如果你喜欢，可以通过捐赠支持它的开发。", "Prepare Yourself मुफ़्त है, बिना विज्ञापन और बिना ट्रैकर के। अगर आपको पसंद है, तो दान देकर इसके विकास में मदद कर सकते हैं।", "Prepare Yourself مجاني، بلا إعلانات ولا متتبعات. إن أعجبك، يمكنك دعم تطويره بتبرّع.")
t("donate_button", "Donate", "Faire un don", "Donar", "捐赠", "दान करें", "تبرّع")
