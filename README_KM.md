# PTS Khmer TTS By Kula

គម្រោងកម្មវិធី TTS ភាសាខ្មែរ ដែលកំពុងសាកល្បងភ្ជាប់ម៉ាស៊ីន Khmer Voice 6.5 ARM32 ជាមួយទិន្នន័យ KHM R8។

## ឯកសារសម្រាប់សាកល្បង

GitHub Actions បង្កើត APK សាកល្បងតែមួយ៖

- ឈ្មោះ៖ `KhmerVoiceR8-ARM32-test.apk`
- ABI៖ `armeabi-v7a` (ARM32)
- ប្រភពម៉ាស៊ីនដើម៖ `incoming/khmer-voice-6.5.apk`
- ទិន្នន័យ KHM R8៖ រក្សាទុកក្នុងគម្រោងដាច់ដោយឡែកពី APK ចាស់ៗ។

## ការបង្កើត

Push ការផ្លាស់ប្ដូរទៅ branch `work/khm-r8-native-engine` ឬចុច Run workflow។ Workflow ស្តង់ដារនឹងបង្កើត និងបង្ហោះ APK តែមួយដែលមានឈ្មោះខាងលើ។

## ស្ថានភាពសាកល្បង

ការផ្ទៀងផ្ទាត់ថា native libraries ត្រូវបានដាក់ក្នុង APK មិនទាន់បញ្ជាក់ថាម៉ាស៊ីនអាចបង្កើតសំឡេងខ្មែរពិតប្រាកដបានទេ។ ត្រូវសាកល្បង synthesis លើឧបករណ៍ Android មុនពេលប្រកាសថាដំណើរការពេញលេញ។
