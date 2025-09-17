import java.rmi.Remote;
import java.rmi.RemoteException;

public interface AuctionService extends Remote {
    boolean bid(String clientName, int bidAmount) throws RemoteException;
    BidInfo getHighestBid() throws RemoteException;
    void exit(String clientName) throws RemoteException;
}
