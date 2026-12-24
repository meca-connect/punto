package mx.punto;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import java.util.UUID;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** One encrypted, atomically replaced set of account registrations per installation. */
final class PlanVault {
    private static final String ALIAS="punto.chatgpt.v1";
    private final SharedPreferences store;
    private final SecretKey key;
    final String host;
    final JSONObject accounts;
    String selected;
    PlanVault(Context c)throws Exception{
        store=c.getSharedPreferences("punto.signin",Context.MODE_PRIVATE);
        String existing=store.getString("host",null);
        host=existing==null?"urn:uuid:"+UUID.randomUUID():existing;
        if(existing==null)PlanHttp.check(store.edit().putString("host",host).commit(),"Cannot save device registration.");
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(ALIAS)){
            KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            gen.generateKey();
        }
        key=(SecretKey)ks.getKey(ALIAS,null);
        selected=store.getString("selected","");
        String saved=store.getString("profiles",null);
        if(saved==null){accounts=new JSONObject();return;}
        String[] parts=saved.split("\\.");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        accounts=new JSONObject(new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),UTF_8));
    }
    JSONObject current(){return accounts.optJSONObject(selected);}
    void save(String id,JSONObject record,boolean activate)throws Exception{
        accounts.put(id,record);
        if(activate)selected=id;
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key);
        String data=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+"."+
            Base64.encodeToString(cipher.doFinal(accounts.toString().getBytes(UTF_8)),Base64.NO_WRAP);
        PlanHttp.check(store.edit().putString("selected",selected).putString("profiles",data).commit(),
                "Could not save sign-in. Check free storage.");
    }
}
