package com.codelry.util.database.swingbench.keys;

public final class DocumentKeys {
    private DocumentKeys() {
    }

    // SOE
    public static String customer(long id) {
        return "customer::" + id;
    }

    public static String address(long id) {
        return "address::" + id;
    }

    public static String card(long id) {
        return "card::" + id;
    }

    public static String order(long id) {
        return "order::" + id;
    }

    public static String orderItem(long orderId, int lineId) {
        return "order_item::" + orderId + "::" + lineId;
    }

    public static String inventory(int productId, int warehouseId) {
        return "inventory::" + productId + "::" + warehouseId;
    }

    public static String warehouse(int id) {
        return "warehouse::" + id;
    }

    public static String product(int id) {
        return "product::" + id;
    }

    public static String productDescription(int productId, String languageId) {
        return "product_desc::" + productId + "::" + languageId;
    }

    public static String logon(long id) {
        return "logon::" + id;
    }

    public static String newLogon() {
        return "logon::" + java.util.UUID.randomUUID();
    }

    public static String category(int id) {
        return "category::" + id;
    }

    public static String metadata(String key) {
        return "metadata::" + key;
    }

    // TPC-C
    public static String tpccWarehouse(int wId) {
        return "wh::" + wId;
    }

    public static String tpccDistrict(int wId, int dId) {
        return "d::" + wId + "::" + dId;
    }

    public static String tpccCustomer(int wId, int dId, int cId) {
        return "c::" + wId + "::" + dId + "::" + cId;
    }

    public static String tpccItem(int iId) {
        return "item::" + iId;
    }

    public static String tpccStock(int wId, int iId) {
        return "stock::" + wId + "::" + iId;
    }

    public static String tpccOrder(int wId, int dId, int oId) {
        return "o::" + wId + "::" + dId + "::" + oId;
    }

    public static String tpccNewOrder(int wId, int dId, int oId) {
        return "no::" + wId + "::" + dId + "::" + oId;
    }

    /** One document per district: oldest undelivered order id and the next order id. */
    public static String tpccNewOrderHead(int wId, int dId) {
        return "noh::" + wId + "::" + dId;
    }

    public static String tpccCustomerName(int wId, int dId, String last) {
        return "cn::" + wId + "::" + dId + "::" + last;
    }

    public static String tpccMetadata() {
        return "meta::tpcc";
    }

    public static String tpccOrderLine(int wId, int dId, int oId, int olNumber) {
        return "ol::" + wId + "::" + dId + "::" + oId + "::" + olNumber;
    }

    public static String tpccHistory() {
        return "h::" + java.util.UUID.randomUUID();
    }
}
