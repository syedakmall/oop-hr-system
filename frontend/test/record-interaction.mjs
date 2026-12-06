import { writeFile } from 'node:fs/promises';
import { setTimeout as delay } from 'node:timers/promises';

// Record only the isolated test viewport. Encode its frames using Edge's built-in WebM encoder.
export async function recordInteraction(send, file, interact) {
  if (!file) return interact();
  const frames = [];
  let running = true;
  const capture = (async () => {
    while (running) {
      const { data } = await send('Page.captureScreenshot', { format: 'jpeg', quality: 72 });
      frames.push({ time: Date.now(), data });
      await delay(75);
    }
  })();
  try {
    await delay(200);
    await interact();
    await delay(500);
  } finally {
    running = false;
    await capture;
  }

  const result = await send('Runtime.evaluate', {
    expression: `(async frames => {
      const canvas = document.createElement('canvas');
      const ctx = canvas.getContext('2d');
      const stream = canvas.captureStream(15);
      const recorder = new MediaRecorder(stream, { mimeType: 'video/webm;codecs=vp8' });
      const chunks = [];
      recorder.ondataavailable = e => chunks.push(e.data);
      const stopped = new Promise(resolve => { recorder.onstop = resolve; });
      for (let i = 0; i < frames.length; i++) {
        const img = new Image();
        img.src = 'data:image/jpeg;base64,' + frames[i].data;
        await img.decode();
        if (i === 0) { canvas.width = img.width; canvas.height = img.height; recorder.start(); }
        ctx.drawImage(img, 0, 0);
        await new Promise(resolve => setTimeout(resolve, frames[i+1] ? frames[i+1].time - frames[i].time : 100));
      }
      recorder.stop();
      await stopped;
      stream.getTracks().forEach(track => track.stop());
      const reader = new FileReader();
      const complete = new Promise(resolve => { reader.onload = () => resolve(reader.result.split(',')[1]); });
      reader.readAsDataURL(new Blob(chunks, { type: 'video/webm' }));
      return complete;
    })(${JSON.stringify(frames)})`,
    awaitPromise: true, returnByValue: true,
  });
  if (!result.result.value) throw new Error('Browser recording could not be encoded');
  await writeFile(file, Buffer.from(result.result.value, 'base64'));
}
