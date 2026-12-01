package nl.puurkroatie.rds.docgen.context;

import java.util.List;

public class SupplierContext {

    private String key;
    private String name;
    private List<AddressContext> addresses;
    /** Telefoonnummer; leeg = "" (nooit null, zodat ${l.supplier.telephone} in een template werkt). */
    private String telephone = "";

    public SupplierContext(String key, String name, List<AddressContext> addresses) {
        this.key = key;
        this.name = name;
        this.addresses = addresses;
    }

    public SupplierContext(String key, String name, List<AddressContext> addresses, String telephone) {
        this(key, name, addresses);
        this.telephone = telephone == null ? "" : telephone;
    }

    /** Geen leverancier (bij een losse accommodatie): lege velden, zodat een template er geen fout op geeft. */
    public static SupplierContext none() {
        return new SupplierContext("", "", List.of(), "");
    }

    public String getKey() {
        return key;
    }

    public String getName() {
        return name;
    }

    public List<AddressContext> getAddresses() {
        return addresses;
    }

    public String getTelephone() {
        return telephone;
    }
}
