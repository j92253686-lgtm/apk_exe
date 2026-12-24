// MediaPipe 라이브러리/모델을 app/vendor 로 복사 (오프라인 실행용)
const fs = require('fs');
const path = require('path');
const root = path.join(__dirname, '..');
const dst = path.join(root, 'app', 'vendor', 'mediapipe');
const src = path.join(root, 'node_modules', '@mediapipe', 'tasks-vision');
fs.mkdirSync(path.join(dst, 'wasm'), { recursive: true });
if (fs.existsSync(src)) {
  fs.copyFileSync(path.join(src, 'vision_bundle.mjs'), path.join(dst, 'vision_bundle.mjs'));
  for (const f of fs.readdirSync(path.join(src, 'wasm'))) fs.copyFileSync(path.join(src, 'wasm', f), path.join(dst, 'wasm', f));
  console.log('MediaPipe 라이브러리 복사 완료');
} else {
  console.warn('@mediapipe/tasks-vision 없음 → CDN 사용');
}
const model = path.join(dst, 'face_landmarker.task');
console.log(fs.existsSync(model) ? '얼굴 모델 포함됨' : '얼굴 모델 없음 → 첫 실행 시 인터넷에서 받음');
