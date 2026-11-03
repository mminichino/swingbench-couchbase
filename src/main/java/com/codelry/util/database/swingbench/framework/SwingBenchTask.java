package com.codelry.util.database.swingbench.framework;

import com.codelry.util.database.swingbench.connection.CouchbaseSession;

import java.util.Map;

public abstract class SwingBenchTask {
    public static final String SESSION = "couchbase.session";
    public static final String SCOPE = "couchbase.scope";
    public static final String PARAMS = "task.params";

    private String id;
    private String shortName;

    public void setId(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public void setShortName(String shortName) {
        this.shortName = shortName;
    }

    public String getShortName() {
        return shortName;
    }

    public abstract void init(Map<String, Object> params) throws SwingBenchException;

    public abstract void execute(Map<String, Object> params) throws SwingBenchException;

    public void close() {
    }

    protected static CouchbaseSession session(Map<String, Object> params) {
        return (CouchbaseSession) params.get(SESSION);
    }

    protected void thinkSleep(Map<String, Object> params) {
        Object minObj = params.get("thinkMinMs");
        Object maxObj = params.get("thinkMaxMs");
        int min = minObj instanceof Number n ? n.intValue() : 0;
        int max = maxObj instanceof Number n ? n.intValue() : 0;
        if (max <= 0 && min <= 0) {
            return;
        }
        int sleep = RandomGenerator.randomInteger(min, Math.max(min, max));
        if (sleep > 0) {
            try {
                Thread.sleep(sleep);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
