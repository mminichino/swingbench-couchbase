package com.codelry.util.database.swingbench.benchmarks.tpcc;

import com.codelry.util.database.swingbench.framework.RandomGenerator;
import com.codelry.util.database.swingbench.framework.SwingBenchException;
import com.codelry.util.database.swingbench.keys.DocumentKeys;
import com.couchbase.client.core.error.DocumentNotFoundException;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonArray;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.kv.GetResult;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class StockLevelTransaction extends TPCTransaction {
    @Override
    public void init(Map<String, Object> params) throws SwingBenchException {
        fetchWarehouseCount(params);
    }

    @Override
    public void execute(Map<String, Object> params) throws SwingBenchException {
        Scope scope = tpccScope(params);
        int wId = RandomGenerator.randomInteger(1, maxWarehouseCount);
        int dId = RandomGenerator.randomInteger(1, TpccSchema.DISTRICTS_PER_WAREHOUSE);
        int threshold = clampInt(10, 1, 100);
        int lookback = 20;

        GetResult district = scope.collection(TpccSchema.DISTRICT).get(DocumentKeys.tpccDistrict(wId, dId));
        int nextOId = district.contentAsObject().getInt("d_next_o_id") == null ? 1
                : district.contentAsObject().getInt("d_next_o_id");
        int low = Math.max(1, nextOId - lookback);
        if (low >= nextOId) {
            return;
        }

        Set<Integer> itemIds = new HashSet<>();
        List<JsonObject> recent = Flux.range(low, nextOId - low)
                .flatMap(oId -> scope.collection(TpccSchema.ORDERS).reactive()
                        .get(DocumentKeys.tpccOrder(wId, dId, oId))
                        .map(GetResult::contentAsObject)
                        .onErrorResume(DocumentNotFoundException.class, e -> Mono.empty()), 16)
                .collectList()
                .block();
        if (recent != null) {
            for (JsonObject order : recent) {
                JsonArray lines = order.getArray("o_lines");
                if (lines == null) {
                    continue;
                }
                for (int i = 0; i < lines.size(); i++) {
                    Integer itemId = lines.getObject(i).getInt("ol_i_id");
                    if (itemId != null) {
                        itemIds.add(itemId);
                    }
                }
            }
        }

        if (itemIds.isEmpty()) {
            return;
        }
        Flux.fromIterable(itemIds)
                .flatMap(itemId -> scope.collection(TpccSchema.STOCK).reactive()
                        .get(DocumentKeys.tpccStock(wId, itemId))
                        .map(GetResult::contentAsObject)
                        .onErrorResume(DocumentNotFoundException.class, e -> Mono.empty()), 32)
                .filter(stock -> {
                    Number qty = stock.getNumber("s_quantity");
                    return qty != null && qty.intValue() < threshold;
                })
                .count()
                .block();
    }
}
