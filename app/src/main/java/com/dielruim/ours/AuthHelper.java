package com.dielruim.ours;

import android.app.Activity;
import android.content.Context;
import android.os.CancellationSignal;

import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;

import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;

/** Вход через Google и привязка к текущему (анонимному) аккаунту. */
public final class AuthHelper {
    private AuthHelper() {}

    public interface Result {
        void ok();
        void fail(String message);
    }

    public static boolean isGoogleUser() {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        return u != null && !u.isAnonymous();
    }

    /**
     * Показывает системный выбор Google-аккаунта. Если сейчас анонимный вход, аккаунт ПРИВЯЗЫВАЕТСЯ
     * к нему (uid остаётся тем же, пара и данные не теряются). Если этот Google-аккаунт уже был
     * где-то привязан, просто входим в него (так находится старая пара после переустановки).
     */
    public static void signInWithGoogle(Activity act, Result cb) {
        GetGoogleIdOption opt = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(act.getString(R.string.default_web_client_id))
                .build();
        GetCredentialRequest req = new GetCredentialRequest.Builder().addCredentialOption(opt).build();
        CredentialManager cm = CredentialManager.create(act);

        cm.getCredentialAsync(act, req, new CancellationSignal(), ContextCompat.getMainExecutor(act),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse r) {
                        Credential c = r.getCredential();
                        if (!(c instanceof CustomCredential)
                                || !GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(c.getType())) {
                            cb.fail("Неожиданный тип входа");
                            return;
                        }
                        try {
                            GoogleIdTokenCredential g = GoogleIdTokenCredential.createFrom(c.getData());
                            firebaseSignIn(GoogleAuthProvider.getCredential(g.getIdToken(), null), cb);
                        } catch (Exception e) {
                            cb.fail("Не удалось разобрать ответ Google: " + e.getMessage());
                        }
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        cb.fail(e.getMessage() == null ? "Вход отменён" : e.getMessage());
                    }
                });
    }

    private static void firebaseSignIn(AuthCredential ac, Result cb) {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        FirebaseUser cur = auth.getCurrentUser();
        if (cur != null && cur.isAnonymous()) {
            cur.linkWithCredential(ac)
                    .addOnSuccessListener(r -> cb.ok())
                    .addOnFailureListener(e -> {
                        if (e instanceof FirebaseAuthUserCollisionException) {
                            // этот Google уже привязан к другому uid: входим в него
                            plainSignIn(ac, cb);
                        } else {
                            cb.fail("Не удалось привязать аккаунт: " + e.getMessage());
                        }
                    });
        } else {
            plainSignIn(ac, cb);
        }
    }

    private static void plainSignIn(AuthCredential ac, Result cb) {
        FirebaseAuth.getInstance().signInWithCredential(ac)
                .addOnSuccessListener(r -> cb.ok())
                .addOnFailureListener(e -> cb.fail("Не удалось войти: " + e.getMessage()));
    }

    /** Ищет пару, в которой состоит текущий uid (после переустановки / нового телефона). */
    public static void recoverCouple(Context c, Runnable found, Runnable none) {
        String uid = Repo.uid();
        if (uid == null) {
            none.run();
            return;
        }
        Repo.db().collection("couples").whereArrayContains("members", uid).limit(1).get()
                .addOnSuccessListener(q -> {
                    if (!q.isEmpty()) {
                        Prefs.setCoupleId(c, q.getDocuments().get(0).getId());
                        found.run();
                    } else {
                        none.run();
                    }
                })
                .addOnFailureListener(e -> none.run());
    }

    public static void signOut(Context c) {
        Profiles.stop();
        Postcards.stop();
        Prefs.setCoupleId(c, null);
        FirebaseAuth.getInstance().signOut();
    }
}
