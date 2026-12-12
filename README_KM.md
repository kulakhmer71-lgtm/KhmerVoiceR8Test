# Khmer Voice R8 Test

កម្មវិធីសាកល្បងសម្រាប់ការតភ្ជាប់ទៅ Google TTS CDN និងទាញយកកញ្ចប់សំឡេង Khmer R8 (km-KH)។

## អ្វីដែលកម្មវិធីនេះធ្វើ
- សាកល្បងការតភ្ជាប់ទៅកាន់ URL កញ្ចប់ Khmer R8។
- ទាញយកឯកសារ `.zvoice` ទៅក្នុងទំហំផ្ទុកផ្ទាល់ខ្លួនរបស់កម្មវិធី។
- ជ្រើសរើស ZIP ឬ ZVOICE ពីឧបករណ៍ ហើយពិនិត្យថាមាន `km-kh-x-khm_8/voice_metadata` ឬអត់។

## ការកំណត់សំខាន់
នេះជាកម្មវិធី downloader/import checker ប៉ុណ្ណោះ។ វាមិនមែនជា Google TTS engine មិនបង្កើតសំឡេងនិយាយ ហើយមិនដំឡើង voice data ទៅក្នុង Google Text-to-Speech ទេ។ ការប្រើប្រាស់ទិន្នន័យ voice ត្រូវការម៉ាស៊ីន TTS ដែលត្រូវគ្នា និងការផ្ទៀងផ្ទាត់របៀបដំឡើងបន្ថែម។

## Build
GitHub Actions នឹងបង្កើត Debug APK នៅពេល push កូដទៅ branch main។ APK នឹងមានជា Actions artifact។
