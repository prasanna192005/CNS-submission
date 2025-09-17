import java.rmi.RemoteException;
import java.util.ArrayList;
import java.util.List;

public class BullyElection {
    private static final long WAIT_TIME = 300;

    public void startElection(AuctionServer thisServer, ElectionService[] allServers) {
        try {
            int myId = thisServer.getId();
            System.out.println("Server " + myId + " starting bully election");

            List<ElectionService> higherServers = findHigherServers(myId, allServers);

            if (higherServers.isEmpty()) {
                becomeCoordinator(myId, allServers);
            } else {
                notifyHigherServers(myId, higherServers, allServers);
            }
        } catch (RemoteException e) {
            System.out.println("Election failed: " + e.getMessage());
        }
    }

    private List<ElectionService> findHigherServers(int myId, ElectionService[] allServers) {
        List<ElectionService> higherServers = new ArrayList<>();
        for (ElectionService server : allServers) {
            if (server == null) continue;
            try {
                if (server.ping()) {
                    int otherId = server.getId();
                    if (otherId > myId) {
                        higherServers.add(server);
                        System.out.println("Found higher server: " + otherId);
                    }
                }
            } catch (RemoteException e) {
                // Skip unreachable servers
            }
        }
        return higherServers;
    }

    private void becomeCoordinator(int myId, ElectionService[] allServers) {
        System.out.println("Server " + myId + " becomes coordinator (no higher servers)");
        announceToAll(myId, allServers);
    }

    private void notifyHigherServers(int myId, List<ElectionService> higherServers, ElectionService[] allServers) {
        System.out.println("Notifying higher servers...");
        
        // Notify higher servers
        for (ElectionService server : higherServers) {
            try {
                server.startElection(false);
            } catch (RemoteException e) {
                System.out.println("Failed to notify server: " + e.getMessage());
            }
        }

        // Wait for responses
        try {
            Thread.sleep(WAIT_TIME);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }

        // Check if any higher server became coordinator
        boolean coordinatorFound = false;
        for (ElectionService server : higherServers) {
            try {
                if (server instanceof AuctionServer auctionServer && auctionServer.getCoordinatorId() > myId) {
                    coordinatorFound = true;
                    System.out.println("Higher server " + auctionServer.getId() + " became coordinator");
                    break;
                }
            } catch (RemoteException e) {
                // Skip unreachable servers
            }
        }

        // If no response from higher servers, become coordinator
        if (!coordinatorFound) {
            System.out.println("No response from higher servers, server " + myId + " becomes coordinator");
            announceToAll(myId, allServers);
        }
    }

    private void announceToAll(int coordinatorId, ElectionService[] allServers) {
        for (ElectionService server : allServers) {
            if (server != null) {
                try {
                    server.announceCoordinator(coordinatorId);
                } catch (RemoteException e) {
                    System.out.println("Failed to announce to server: " + e.getMessage());
                }
            }
        }
    }
}
