import java.io.Serializable;

public class BidInfo implements Serializable {
    private static final long serialVersionUID = 1L;
    private final String bidder;
    private final int amount;
    
    public BidInfo(String bidder, int amount) {
        this.bidder = bidder;
        this.amount = amount;
    }
    
    public String getBidder() { return bidder; }
    public int getAmount() { return amount; }
}