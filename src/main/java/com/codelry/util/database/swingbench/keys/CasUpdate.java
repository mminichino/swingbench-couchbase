package com.codelry.util.database.swingbench.keys;

import com.couchbase.client.core.error.CasMismatchException;
import com.couchbase.client.java.Collection;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.kv.GetResult;
import com.couchbase.client.java.kv.ReplaceOptions;

import java.util.function.Consumer;

/** Single-document read-modify-write. Retries when another worker updates the same key. */
public final class CasUpdate {
    private CasUpdate() {
    }

    public static void update(Collection collection, String key, Consumer<JsonObject> mutator) {
        CasMismatchException last = null;
        for (int attempt = 0; attempt < 16; attempt++) {
            GetResult gr = collection.get(key);
            JsonObject doc = gr.contentAsObject();
            mutator.accept(doc);
            try {
                collection.replace(key, doc, ReplaceOptions.replaceOptions().cas(gr.cas()));
                return;
            } catch (CasMismatchException e) {
                last = e;
            }
        }
        throw last == null ? new IllegalStateException("CAS update failed for " + key) : last;
    }
}
