package com.bharti.pro.web

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject

/**
 * Native app me jo login kiya, wahi website wale pages me bhi apne aap ho jaye.
 * Email/password phone me Android Keystore se taale (encrypted) me rakhe jaate hain,
 * kahin bheje nahi jaate. Logout par mit jaate hain.
 */
object AutoLogin {
    private fun prefs(ctx: Context): SharedPreferences? = try {
        val key = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            ctx, "bj_login", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (_: Exception) { null }

    fun save(ctx: Context, email: String, pass: String) {
        prefs(ctx)?.edit()?.putString("e", email)?.putString("p", pass)?.apply()
    }

    fun clear(ctx: Context) {
        prefs(ctx)?.edit()?.clear()?.apply()
        try { WebStorage.getInstance().deleteAllData() } catch (_: Exception) {}
        try { CookieManager.getInstance().removeAllCookies(null) } catch (_: Exception) {}
    }

    fun script(ctx: Context, target: String): String? {
        val p = prefs(ctx) ?: return null
        val e = p.getString("e", null) ?: return null
        val pw = p.getString("p", null) ?: return null
        return """
(function(){try{
 if(window.__bjAuto)return; window.__bjAuto=1;
 if(!window.firebase||!firebase.auth)return;
 var a=firebase.auth(), T=${JSONObject.quote(target)};
 var go=function(){ if(/login\.html/.test(location.pathname)) location.replace(T); };
 var done=false;
 var un=a.onAuthStateChanged(function(u){ if(done)return; done=true; try{un&&un();}catch(x){}
   if(u){go();return;}
   a.signInWithEmailAndPassword(${JSONObject.quote(e)},${JSONObject.quote(pw)}).then(go).catch(function(){});
 });
}catch(err){}})();
""".trimIndent()
    }
}
