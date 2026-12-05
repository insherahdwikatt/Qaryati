# React + Vite

This template provides a minimal setup to get React working in Vite with HMR and some ESLint rules.

Currently, two official plugins are available:

- [@vitejs/plugin-react](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react) uses [Oxc](https://oxc.rs)
- [@vitejs/plugin-react-swc](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react-swc) uses [SWC](https://swc.rs/)

## React Compiler

The React Compiler is not enabled on this template because of its impact on dev & build performances. To add it, see [this documentation](https://react.dev/learn/react-compiler/installation).

## Expanding the ESLint configuration

If you are developing a production application, we recommend using TypeScript with type-aware lint rules enabled. Check out the [TS template](https://github.com/vitejs/vite/tree/main/packages/create-vite/template-react-ts) for information on how to integrate TypeScript and [`typescript-eslint`](https://typescript-eslint.io) in your project.

## بطاقة القرية للطباعة أو الحفظ PDF

من تفاصيل القرية اختر **طباعة أو حفظ بطاقة القرية**، ثم **طباعة أو حفظ PDF**
داخل المعاينة. اختر **Save as PDF / حفظ بتنسيق PDF** في نافذة المتصفح. الاسم
المقترح مثل `Qaryati_Battir.pdf`؛ يمكن تغييره عند الحفظ. هذه ميزة طباعة المتصفح،
وليست تنزيل PDF مباشرًا. الورق A4؛ عطّل رؤوس وتذييلات المتصفح إن ظهرت.

تستخدم البطاقة النصوص الموجودة وطلبات GET الحالية فقط. تُجلب السجلات بمرشحات
APPROVED وتُفحص حالتها أيضًا في الواجهة، بغض النظر عن دور المستخدم أو التبويب
المفتوح. أحدث سنة سكان معتمدة تُعرض كبيانات تاريخية مع المصدر؛ تُستبعد النسخ
التي حل محلها تصحيح معتمد، وتُحفظ الروايات المتعددة للسنة نفسها دون ترجيح.

تُختار أول ثلاثة سجلات معتمدة بترتيب ID من كل قسم للتراث والاقتصاد والمرافق؛
النصوص الطويلة تُختصر إلى مقتطف لا يتجاوز 600 محرف تقريبًا مع علامة حذف.
تظهر فقط المراجع المستخدمة، بعناوينها وتواريخ النشر التي يتيحها DTO العام، دون
طلب إدارة المصادر المحمي. تُحذف الحقول والأقسام المجهولة. لا تُحمّل خريطة أو
خطوط أو صور خارجية؛ رابط الموقع يظهر فقط عند وجود زوج إحداثيات صالح مسجل.

فحوص الميزة:

```powershell
node --test src/villageCard.test.mjs
npm run lint
npm run build
```

الاختبار البصري المنفذ في 2026-12-05 شمل حالة عرض مكتملة طويلة، وحالة ناقصة،
وبطاقة بتير من الـAPI المحلي، مع حفظ عينات PDF وفحص صفحاتها. بيانات العرض
الاختبارية لم تُكتب إلى قاعدة البيانات. لم تتغير صلاحيات أو endpoints أو جداول.
