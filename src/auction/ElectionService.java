import java.rmi.Remote;
import java.rmi.RemoteException;

public interface ElectionService extends Remote {
    int getId() throws RemoteException;
    boolean ping() throws RemoteException;

    // Ring election message: pass originId and currentMaxSeen
    void receiveRingElection(int originId, int currentMax) throws RemoteException;

    // Coordinator announcement
    void announceCoordinator(int coordinatorId) throws RemoteException;

    // Start election request from server (convenience)
    void startElection(boolean useRing) throws RemoteException;
}
