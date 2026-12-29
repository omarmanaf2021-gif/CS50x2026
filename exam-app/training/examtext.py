"""Random lines in the language of school exams. A line is a list of tokens; a tuple ('L', text) is a left-to-right unit."""
import random
W=lambda s:s.split()
NOUN={
'علوم':W("الذرة النواة الإلكترون البروتون النيوترون العنصر المركب المخلوط الخلية النبات الحيوان الماء الهواء الأكسجين الهيدروجين الكربون النيتروجين الطاقة القوة السرعة التسارع الكتلة الوزن الكثافة الضغط الحرارة الضوء الصوت المرآة العدسة التيار المقاومة الجهد البطارية المغناطيس الدارة الحمض القاعدة الملح المحلول المذيب المذاب التبخر التكاثف الانصهار التجمد البناء الضوئي التنفس الهضم القلب الدم الرئة الكلية المعدة الدماغ الأعصاب العظام العضلات الجلد البكتيريا الفيروسات الفطريات الطحالب الوراثة الجينات الكروموسوم الشمس الأرض القمر الزهرة عطارد المريخ المشتري الزلازل البراكين الصخور المعادن الغلاف الجوي المسامير الحديدية الخشب النحاس الحديد الألمنيوم الفضة الذهب الأمبير الفولت الأوم الواط الجول النيوتن الباسكال"),
'رياضيات':W("المثلث المستطيل المربع الدائرة المعين المكعب الأسطوانة المخروط الكرة الزاوية القائمة الحادة المنفرجة الضلع القاعدة الارتفاع المساحة المحيط الحجم الطول العرض القطر نصف العدد الأولي الزوجي الفردي النسبة المئوية الكسر العشري المعادلة المتباينة المجهول الجذر التربيعي المتوسط الحسابي الوسيط المنوال الاحتمال الدالة المشتقة التكامل المتجه المصفوفة المضاعف القاسم المشترك الأكبر الأصغر مجموع زوايا التماثل المستقيم النقطة المستوى الإحداثيات الميل"),
'لغة':W("الجملة الفعلية الاسمية الفعل الماضي المضارع الأمر الفاعل المفعول به المبتدأ الخبر الحال التمييز الصفة المضاف إليه حرف الجر الضمير المنصوب المرفوع المجرور المجزوم الإعراب المفرد المثنى الجمع القصيدة الشاعر البيت النص القطعة الكلمة المرادف الضد المعنى التشبيه الاستعارة الهمزة التاء المربوطة الألف اللينة الكاتب القصة الرسالة الخطبة المقالة الفقرة العنوان الفكرة الرئيسة"),
'اجتماعيات':W("الدولة العاصمة الحدود القارة المحيط البحر النهر الجبل السهل الصحراء المناخ السكان الهجرة الزراعة الصناعة التجارة النفط الثروة الخريطة خط الاستواء العرض الطول الحضارة المعركة الفتح الخليفة الدولة الأموية العباسية العثمانية الثورة الاستقلال الوحدة المعاهدة الجزيرة العربية مكة المدينة بغداد دمشق القاهرة القدس صنعاء عمان بيروت الرياض طرابلس تونس الجزائر الرباط الخرطوم التاريخ الجغرافيا الوطن الدستور القانون الحقوق الواجبات"),
'إسلامية':W("الصلاة الزكاة الصوم الحج الوضوء الطهارة الإيمان التوحيد القرآن السورة الآية الحديث السنة الرسول الصحابة الهجرة الغزوة الفرائض النوافل الحلال الحرام الصدق الأمانة الصبر الشكر التوبة الدعاء المسجد القبلة الأذان التجويد الإدغام الإظهار الإخفاء الإقلاب الميراث الأخلاق الوالدين الجار النبي الأنبياء الملائكة الكتب"),
'حاسوب':W("الحاسوب الشاشة الفأرة المعالج الذاكرة البرنامج الملف المجلد الشبكة الإنترنت البيانات الجدول الخلية الدالة الخوارزمية المتغير الشرط التكرار النظام التشغيل الطابعة القرص البريد الإلكتروني الفيروس الحماية")}
ALL=[w for v in NOUN.values() for w in v]
ORD=W("الأول الثاني الثالث الرابع الخامس السادس السابع الثامن التاسع العاشر");GR=ORD+["الحادي عشر","الثاني عشر"]
SUBJ=["العلوم","الرياضيات","اللغة العربية","اللغة الإنجليزية","الفيزياء","الكيمياء","الأحياء","التاريخ","الجغرافيا","التربية الإسلامية","الحاسوب","التربية الوطنية","الاجتماعيات","القرآن الكريم","العلوم العامة","الهندسة","الجبر","الإحصاء","الفقه","النحو","الأدب"]
ASK=["ضع علامة (✓) أو (✗) أمام العبارات التالية","ضع إشارة (✓) أمام العبارة الصحيحة و (✗) أمام العبارة الخاطئة","اختر الإجابة الصحيحة","اختر الإجابة الصحيحة مما بين القوسين","اختر الإجابة الصحيحة من بين الإجابات المعطاة","أكمل الفراغات التالية","أكمل الفراغ بما يناسبه","أكمل ما يأتي بالكلمة المناسبة","علل لما يأتي","علل ما يلي تعليلا علميا","عرف ما يلي","عرف المصطلحات التالية","قارن بين كل من","أجب عن الأسئلة التالية","أجب عن جميع الأسئلة الآتية","احسب ناتج ما يلي","أوجد ناتج ما يلي","أوجد قيمة س في كل مما يأتي","حل المعادلات التالية","اذكر ثلاثة من","اذكر السبب","وضح بالرسم مع كتابة البيانات","ارسم الشكل التالي ثم أجب","اشرح باختصار","صل من العمود الأول ما يناسبه من العمود الثاني","صل بين العمود أ والعمود ب","أعرب ما تحته خط","استخرج من النص ما يلي","اقرأ النص التالي ثم أجب عن الأسئلة","صوب الخطأ في العبارات التالية","رتب ما يلي تصاعديا","رتب الأعداد التالية تنازليا","اكتب المصطلح العلمي الدال على العبارات التالية","ماذا يحدث في الحالات التالية","ما المقصود بكل من","ما الفرق بين","حول إلى الوحدة المطلوبة","بسط العبارات التالية","ضع دائرة حول رمز الإجابة الصحيحة","هات مثالا على كل مما يأتي","اكتب معادلة كيميائية موزونة","من القائل وما المناسبة","تأمل الشكل المقابل ثم أجب","أثبت صحة ما يلي","ضع خطا تحت الإجابة الصحيحة"]
STEM=["تتكون {n} من {n} و{b}","يتم {n} في {n}","تقاس {n} بوحدة {n}","وحدة قياس {n} هي","{n} هو أحد أنواع {n}","تعتبر {n} من أهم {n}","يؤدي نقص {n} إلى زيادة {n}","تقع {n} في الجهة الشمالية من {n}","من خصائص {n}","من أهم أسباب {n}","{n} الأقرب إلى {n} هو","تنتقل {n} من {n} إلى {n}","عدد {n} في {n} يساوي","ما هي وظيفة {n} في جسم الإنسان","كيف تتم عملية {n}","لماذا تختلف {n} عن {n}","أين توجد {n}","متى حدثت {n}","من هو مؤسس {n}","ما أثر {n} على {n}","اذكر أهمية {n} في حياتنا","تدور {n} حول {n}","لا توجد {n} بدون {n}","يطفو {n} على سطح {n}","تصدأ {n} عند تعرضها للهواء الرطب","يحتوي {n} على نسبة كبيرة من {n}","مساحة {n} = {n} × {n}","مجموع زوايا {n} يساوي","إذا كان طول {n} ضعف عرضه فما محيطه","يتجمد الماء عند درجة","اشترى أحمد كتابا بمبلغ","سافر خالد من {n} إلى {n}","كتب الطالب الدرس","قرأ محمد القصة في المكتبة","العلم نور والجهل ظلام","يسمى {n} الذي يحيط {n}","عرف {n}","قارن بين {n} و{b}","{n} و{b} من {n}","يستخدم {n} في صناعة {n}","كلما زادت {n} قلت {n}","تنقسم {n} إلى قسمين هما","هو الذي ينتج عن {n}","هي عملية تحويل {n} إلى {n}","العلاقة بين {n} و{b} علاقة طردية","فاز الفريق في المباراة","في الشكل المقابل","احسب {n} إذا علمت أن {n} تساوي"]
END=["مع تمنياتي لكم بالنجاح","مع تمنياتي لكم بالتوفيق والنجاح","بالتوفيق والنجاح","انتهت الأسئلة","مع أطيب التمنيات بالنجاح","والله ولي التوفيق","وفقكم الله","بالتوفيق للجميع","معلم المادة","معلمة المادة","مدير المدرسة","مدرس المادة","أعد الأسئلة","لا تنس كتابة اسمك","انتبه إلى نظافة الورقة"]
NAME=W("أحمد محمد خالد علي سالم فاطمة مريم سارة يوسف إبراهيم حسن حسين عمر عبدالله عبدالرحمن نور هدى ليلى زينب صالح ناصر سعيد طارق ماجد وليد أمل منى سمير كمال")
UNIT=W("سم متر كم كجم جرام لتر ثانية دقيقة ساعة نيوتن جول واط فولت أمبير درجة م سم² م²")
E_ASK=["Choose the correct answer","Put (T) or (F)","Complete the sentences","Answer the following questions","Correct the underlined words","Read the passage and answer","Match column A with column B","Write a short paragraph about your family","Fill in the blanks","Give the meaning of these words","Rewrite the sentences","Do as shown between brackets","Circle the right answer","Translate into Arabic"]
E_S=["She goes to school every day","There are three apples in the box","The sun rises in the east","Cats can not fly","My father works in a bank","I have never been to London","He is playing football now","They went to the market yesterday","What time do you get up","Water boils at 100 degrees","We should help our parents","This book is mine","How many days are there in a week","Paris is the capital of France","Good luck","Student name","Grade","Time","Marks","English exam","He has two brothers and one sister"]
ELEM=["H2O","CO2","O2","H2","NaCl","HCl","NaOH","H2SO4","CaCO3","Fe2O3","CH4","NH3","CuSO4","N2","Cl2","MgO","KOH","Ca(OH)2"]
def num(R):
    k=R.random();return str(R.randint(0,20) if k<.5 else R.randint(10,999) if k<.85 else R.randint(1000,2030)) if k<.93 else f"{R.randint(0,99)}.{R.randint(1,99)}"
def formula(R):
    n=lambda:num(R);v=R.choice("xyzabnmst");k=R.randrange(16)
    s=[f"{R.randint(2,12)}{v} + {n()} = {n()}",f"{n()} - {n()} = …",f"{n()} × {n()} = …",f"{n()} ÷ {n()} = …",f"{n()}/{n()} + {n()}/{n()} = …",f"{v}² - {R.randint(2,9)}{v} + {n()} = 0",f"f({v}) = {R.randint(2,9)}{v}² + {n()}",f"F = m × a",f"V = I R",f"{n()} + {n()} = {n()}",f"{R.choice(ELEM)} + {R.choice(ELEM)}",f"{R.choice('ABC')}{R.choice('DEF')} = {n()} cm",f"√{n()} = …",f"{n()} > {n()}",f"{n()}% = …",f"({R.randint(1,9)}{v} - {n()})({v} + {n()})"][k]
    return ('L',s)
def noun(R,W2):return R.choice(ALL) if R.random()<.72 else R.choice(W2)
def stem(R,W2):
    s=R.choice(STEM)
    while '{n}' in s:s=s.replace('{n}',noun(R,W2),1)
    return s.replace('{b}',noun(R,W2)).split()
def marks(R):return R.choice(["({} درجات)","({} درجات)","({} علامات)","({})","[{} درجات]"]).format(R.choice([1,2,3,4,5,6,8,10,12,15,20])).split() if R.random()<.95 else W("(درجتان)")
def lead(R):
    n=R.randint(1,12);return R.choice(["{}-","{}-","{}-","{})","{}.","({})"]).format(n)
OPT=[["أ","ب","ج","د"]]
def option_text(R,W2):
    k=R.random()
    return [noun(R,W2)] if k<.55 else [num(R)] if k<.75 else [num(R),R.choice(UNIT)] if k<.85 else [R.choice(ALL),R.choice(W2)]
def line(R,W2,WE):
    """returns (tokens, rtl). None inside tokens = a wide gap."""
    k=R.random()
    if k<.06:  # English
        c=R.random();s=R.choice(E_S) if c<.4 else f"Q{R.randint(1,6)}: {R.choice(E_ASK)}: ({R.randint(1,12)} marks)" if c<.6 else " ".join(R.choice(WE) for _ in range(R.randint(2,7))) if c<.8 else "  ".join(f"{l}) {R.choice(WE)}" for l in 'abcd')
        t=s.split()
        if R.random()<.4:t=[f"{R.randint(1,9)}-"]+t
        if R.random()<.25:t.insert(R.randint(1,len(t)),"…")
        return t,False
    if k<.10:return [formula(R)],R.random()<.5
    if k<.22:  # question heading
        h=f"السؤال {R.choice(ORD)}" if R.random()<.75 else f"س{R.randint(1,9)}"
        t=(h+R.choice([":",":",""," :"])).split()+R.choice(ASK).split()
        if R.random()<.6:t[-1]+=":"
        if R.random()<.7:t+=([None] if R.random()<.4 else [])+marks(R)
        return t,True
    if k<.34:  # header fields
        f=lambda:R.choice([f"الصف: {R.choice(GR)}",f"المادة: {R.choice(SUBJ)}",f"الزمن: {R.choice(['ساعة','ساعتان','ساعة ونصف','45 دقيقة','نصف ساعة'])}",f"الدرجة: {R.randint(10,100)}","الاسم: …","اسم الطالب: …",f"التاريخ: {R.randint(1,30)}/{R.randint(1,12)}/20{R.randint(20,30)}",f"الشعبة: {R.choice('أبجد')}","اختبار مادة "+R.choice(SUBJ),f"امتحان {R.choice(SUBJ)} للصف {R.choice(GR)}",f"اختبار الشهر {R.choice(ORD)}",f"الفصل الدراسي {R.choice(ORD[:2])}","بسم الله الرحمن الرحيم","المدرسة: …","وزارة التربية والتعليم",f"معلم المادة: {R.choice(NAME)} {R.choice(NAME)}",f"العام الدراسي 20{R.randint(20,30)}/20{R.randint(20,31)}"])
        t=f().split()
        for _ in range(R.choice([0,0,1,1,2])):t+=[None]+f().split()
        return t,True
    if k<.46:  # options
        t=[];m=R.choice(["{}-","{}-","{})","({})","{}."]);n=R.choice([2,3,4,4])
        for l in "أبجد"[:n]:t+=([None] if t and R.random()<.8 else [])+[m.format(l)]+option_text(R,W2)
        return t,True
    if k<.50:return R.choice(END).split()+([None]+[R.choice(["معلم المادة:","أ/"]).split()[-1],R.choice(NAME),R.choice(NAME)] if R.random()<.3 else []),True
    if k<.60:  # item with formula or numbers
        t=[R.choice([lead(R),R.choice("أبجد")+R.choice([")","-"])])]
        if R.random()<.5:t+=stem(R,W2)
        t+=[formula(R)] if R.random()<.6 else [num(R),R.choice(UNIT)]
        return t,True
    if k<.72:  # plain frequent words: general language
        return [R.choice(W2) for _ in range(R.randint(2,9))],True
    t=([lead(R)] if R.random()<.7 else [])+stem(R,W2)  # statements
    if R.random()<.2:t+=stem(R,W2)
    c=R.random()
    if c<.3:t+=["(",")"] if R.random()<.8 else ["(…)"]
    elif c<.55:t.insert(R.randint(1,len(t)),"…")
    elif c<.65:t[-1]+="؟"
    elif c<.75:t[-1]+="."
    elif c<.8:t[-1]+=":"
    if R.random()<.12:t.insert(R.randint(1,len(t)),R.choice([('L',R.choice(ELEM)),num(R)]))
    if R.random()<.1 and len(t)>4:i=R.randint(1,len(t)-2);t[i]=t[i]+"،" if isinstance(t[i],str) and t[i][-1].isalpha() else t[i]
    return t,True
EAST=str.maketrans('0123456789','٠١٢٣٤٥٦٧٨٩')
def integers(R,W2=None,WE=None):
    """Lines about negative numbers, absolute values and comparisons. With ١٢٣ digits a sum runs from right to left."""
    n=lambda:str(R.randint(1,12) if R.random()<.65 else R.randint(13,150) if R.random()<.8 else R.randint(151,5000))
    z=lambda:('-' if R.random()<.5 else '')+n() if R.random()<.97 else '0'
    def term():
        k=R.random()
        return z() if k<.68 else f"|{z()}|" if k<.86 else f"-|{z()}|" if k<.9 else f"({z()})" if k<.96 else f"{n()}/{R.randint(2,12)}"
    def sum_():
        t=[term()]
        for _ in range(R.choice([1,1,1,2])):t+=[R.choice("++--×÷×"),term()]
        return t
    east=R.random()<.72;k=R.random();blank=lambda:["…"] if R.random()<.7 else []
    if k<.30:m,rtl=sum_()+["="]+(blank() if R.random()<.8 else [z()]),None
    elif k<.48:m,rtl=(sum_() if R.random()<.35 else [term()])+[R.choice(["◯","◯","◯","<",">","="])]+(sum_() if R.random()<.35 else [term()]),None
    else:m,rtl=[],True
    if rtl is None:
        lead_=R.choice([[],[],[f"{R.randint(1,12)}-"],[R.choice("أبجدهـ")+R.choice(")-")]])
        if east:return [w.translate(EAST) for w in lead_+m],True
        u=('L'," ".join(m));return (lead_+[u],True) if lead_ and R.random()<.6 else ([u],False)
    w=lambda s:s.split()
    if k<.62:   # choices
        l=R.choice(["{}-","{})","{}."]);t=[]
        for q in "أبجد":t+=([None] if t else [])+[l.format(q)]+[z()]
        if R.random()<.35:t=[x for x in t if x is None or x[0] not in "أبجد"]
    elif k<.72:
        t=w(R.choice(["رتب الأعداد الآتية تنازليا:","رتب الأعداد التالية تصاعديا:","رتب تنازليا:","الأعداد"]))
        for i in range(R.randint(3,6)):t+=(["،"] if i else [])+[z()]
    else:
        t=w(R.choice(["معكوس العدد {} هو …","القيمة المطلقة للعدد {} هي …","العدد {} يقع على يسار الصفر","مثل العدد {} والعدد {} على خط الأعداد","ناتج جمع العدد {} مع معكوسه يساوي …","درجة الحرارة {} تحت الصفر","نعبر عن خسارة تاجر {} دينار بالعدد الصحيح","أكبر عدد صحيح سالب هو {}","المحايد الضربي لعملية ضرب الأعداد الصحيحة هو …","العدد السابق للعدد {} هو …","أجد ناتج: {}","ما العدد الذي إذا أضيف إلى {} كان الناتج {}","ضع إشارة > أو < أو = :","تمثل الأعداد السالبة على خط الأعداد على … الصفر","الإشارة الموجبة تعبر عن الربح","انخفضت درجة الحرارة من {} إلى {}","الخاصية المستخدمة هي التبديل"]))
        t=[x.format(z()) if '{}' in x else x for x in t]
        if R.random()<.5:t=[f"{R.randint(1,12)}{R.choice('-).')}"]+t
    if east:t=[x if x is None else x.translate(EAST) for x in t]
    return t,True
