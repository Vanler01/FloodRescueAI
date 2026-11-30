// ก๊อปเป็น config.js แล้วใส่ค่า firebaseConfig ของ "เว็บแอป" จาก Firebase console (Project settings → Your apps → Web)
// ค่าเหล่านี้ไม่ใช่ความลับ (ความปลอดภัยอยู่ที่ database.rules.json) แต่ config.js ไม่ขึ้น git
window.FR_CONFIG = {
  emulator: false,
  firebase: {
    apiKey: "ใส่ค่า", authDomain: "floodrescue-test.firebaseapp.com", projectId: "floodrescue-test",
    databaseURL: "https://floodrescue-test-default-rtdb.asia-southeast1.firebasedatabase.app", appId: "ใส่ค่า",
  },
  // fixedLocation: [7.00862, 100.47471],   // ทดสอบเท่านั้น: ไม่ใช้ GPS จริง
};
