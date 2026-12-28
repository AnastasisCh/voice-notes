function toBase64(buffer: ArrayBuffer): string {
  const bytes = new Uint8Array(buffer);
  let binary = "";
  for (let i = 0; i < bytes.length; i += 8192) {
    binary += String.fromCharCode(...bytes.subarray(i, i + 8192));
  }
  return btoa(binary);
}

export default {
  async fetch(request, env) {
    if (request.method !== "POST") {
      return new Response("Method not allowed", { status: 405 });
    }
    if (!env.APP_KEY || request.headers.get("X-App-Key") !== env.APP_KEY) {
      return new Response("Unauthorized", { status: 401 });
    }

    const audio = await request.arrayBuffer();
    if (audio.byteLength === 0) {
      return Response.json({ error: "Empty audio" }, { status: 400 });
    }

    try {
      const result = await env.AI.run("@cf/openai/whisper-large-v3-turbo", {
        audio: toBase64(audio),
        language: "el",
        initial_prompt:
          "Σημειώσεις στα ελληνικά με αγγλικούς όρους: meeting, deploy, API, backend, email.",
      });
      return Response.json({ text: result.text });
    } catch (err) {
      console.error(err);
      return Response.json({ error: "Transcription failed" }, { status: 502 });
    }
  },
} satisfies ExportedHandler<Env>;