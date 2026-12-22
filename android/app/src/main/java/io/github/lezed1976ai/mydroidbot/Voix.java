package io.github.lezed1976ai.mydroidbot;

import android.Manifest;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/** Reconnaissance vocale du téléphone. */
class Voix implements RecognitionListener {
    private final MainActivity act;
    private SpeechRecognizer rec;
    private int session;

    Voix(MainActivity a) { act = a; }

    void demarrer(int id, String langue) {
        arreter();
        session = id;
        if (!SpeechRecognizer.isRecognitionAvailable(act)) { envoyer("erreur", "\"service-absent\""); return; }
        act.autoriser(new String[]{Manifest.permission.RECORD_AUDIO}, ok -> {
            if (session != id) return;
            if (!ok) { envoyer("erreur", "\"not-allowed\""); return; }
            rec = SpeechRecognizer.createSpeechRecognizer(act);
            rec.setRecognitionListener(this);
            rec.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, langue)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5));
        });
    }

    void arreter(int id) { if (id == session) arreter(); }

    void arreter() {
        session = 0;
        if (rec != null) { rec.setRecognitionListener(null); rec.destroy(); rec = null; }
    }

    private void envoyer(String type, String valeur) {
        if (session != 0) act.js("__pont.voix(" + session + ",'" + type + "'," + valeur + ")");
    }

    private void texte(Bundle b, boolean fini) {
        ArrayList<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        JSONArray p = new JSONArray();
        if (l != null) for (String s : l) if (s != null && !s.trim().isEmpty()) p.put(s);
        if (p.length() == 0) { if (fini) envoyer("erreur", "\"no-speech\""); return; }
        envoyer("texte", "{phrases:" + p + ",fini:" + fini + "}");
    }

    @Override public void onReadyForSpeech(Bundle b) { envoyer("debut", "null"); }
    @Override public void onPartialResults(Bundle b) { texte(b, false); }
    @Override public void onResults(Bundle b) { texte(b, true); }
    @Override public void onError(int e) {
        String c;
        switch (e) {
            case SpeechRecognizer.ERROR_NO_MATCH: case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: c = "no-speech"; break;
            case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: c = "network"; break;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: c = "not-allowed"; break;
            default: c = "android-" + e;
        }
        envoyer("erreur", JSONObject.quote(c));
    }
    @Override public void onBeginningOfSpeech() { }
    @Override public void onRmsChanged(float v) { }
    @Override public void onBufferReceived(byte[] b) { }
    @Override public void onEndOfSpeech() { }
    @Override public void onEvent(int t, Bundle b) { }
}
