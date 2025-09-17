import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class AuctionServer extends UnicastRemoteObject implements AuctionService, ElectionService {
    private final int id;
    private final String name; // e.g., AuctionService_1
    private final ConcurrentHashMap<String, Integer> bids = new ConcurrentHashMap<>();
    private volatile int coordinatorId = -1;
    private volatile boolean alive = true;

    // For demo single-JVM: references to other servers (ElectionService stubs)
    private ElectionService[] allServers; // set by ServerMain after creation
    private int neighborIndex = -1; // index in allServers for ring

    public AuctionServer(int id, String name) throws RemoteException {
        super();
        this.id = id;
        this.name = name;
    }

    // ---------- AuctionService methods ----------
    @Override
    public synchronized boolean bid(String clientName, int bidAmount) throws RemoteException {
        checkAlive();
        bids.put(clientName, bidAmount);
        System.out.println("Server " + id + " received bid from " + clientName + ": " + bidAmount);
        return true;
    }

    @Override
    public synchronized BidInfo getHighestBid() throws RemoteException {
        checkAlive();
        if (bids.isEmpty()) {
            return null;
        }
        return bids.entrySet()
                .stream()
                .max(Map.Entry.comparingByValue())
                .map(entry -> new BidInfo(entry.getKey(), entry.getValue()))
                .orElse(null);
    }

    @Override
    public synchronized void exit(String clientName) throws RemoteException {
        checkAlive();
        bids.remove(clientName);
        System.out.println("Server " + id + ": Client " + clientName + " has exited");
    }

    private void checkAlive() throws RemoteException {
        if (!alive) {
            throw new RemoteException("Server " + id + " is down");
        }
    }

    // ---------- ElectionService methods ----------
    @Override
    public int getId() throws RemoteException {
        return id;
    }

    @Override
    public boolean ping() throws RemoteException {
        return alive;
    }

    @Override
    public void receiveRingElection(int originId, int currentMax) throws RemoteException {
        if (!alive) {
            throw new RemoteException("Server " + id + " is down; cannot process ring election.");
        }

        // If we're already participating in an election with a higher origin ID, ignore this one
        if (currentMax > 0 && originId < currentMax) {
            System.out.println("Server " + id + " ignoring election from " + originId + " as already in election with " + currentMax);
            return;
        }

        // Determine coordinator eligibility based on server state
        boolean isEligible = alive && !bids.isEmpty(); // Prefer active servers with client connections
        int newMax;
        
        if (isEligible) {
            // Calculate a score based on multiple factors
            int score = id;  // Base score is the server ID
            score += bids.size() * 10;  // More clients = higher score
            score += (System.currentTimeMillis() % 2 == 0) ? 5 : 0;  // Random factor
            newMax = Math.max(currentMax, score);
        } else {
            newMax = currentMax;
        }
        
        System.out.println("Server " + id + " received ring election message (origin=" + originId + 
                         ", currentMax=" + currentMax + ", eligible=" + isEligible + 
                         ", score=" + (isEligible ? newMax : "N/A") + ") -> newMax=" + newMax);

        // If the message returned to the origin, announce coordinator
        if (originId == id) {
            System.out.println("Server " + id + " detected full circle. Coordinator chosen: " + newMax);
            // Announce to all servers in parallel for faster completion
            Thread[] announcers = new Thread[allServers.length];
            for (int i = 0; i < allServers.length; i++) {
                final int index = i;
                announcers[i] = new Thread(() -> {
                    try {
                        ElectionService server = allServers[index];
                        if (server != null) {
                            server.announceCoordinator(newMax);
                        }
                    } catch (RemoteException e) {
                        System.out.println("Failed to announce to server " + (index + 1) + ": " + e.getMessage());
                    }
                });
                announcers[i].start();
            }
            
            // Wait for all announcements to complete
            for (Thread t : announcers) {
                try {
                    t.join(1000); // timeout after 1 second
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return;
        }

        // Forward election message in a separate thread to avoid blocking
        CompletableFuture.runAsync(() -> {
            int maxRetries = 3;
            int retryDelay = 100; // base delay in milliseconds
            boolean forwarded = false;
            int n = allServers.length;
            int next = neighborIndex;

            for (int retry = 0; retry < maxRetries && !forwarded; retry++) {
                // Try all servers in sequence until one succeeds
                for (int i = 0; i < n && !forwarded; i++) {
                    try {
                        ElectionService candidate = allServers[next];
                        if (candidate != null && candidate.ping()) {
                            candidate.receiveRingElection(originId, newMax);
                            forwarded = true;
                            // Update neighbor for future elections if we had to skip
                            if (next != neighborIndex) {
                                System.out.println("Server " + id + " updating neighbor from " + (neighborIndex + 1) + " to " + (next + 1));
                                neighborIndex = next;
                            }
                            System.out.println("Server " + id + " successfully forwarded to server " + (next + 1));
                            break;
                        }
                    } catch (RemoteException e) {
                        System.out.println("Server " + id + " failed to forward to server " + (next + 1));
                    }
                    next = (next + 1) % n;
                }

                // If we haven't found a working server and this isn't the last retry,
                // wait before the next attempt using CompletableFuture's delayed execution
                if (!forwarded && retry < maxRetries - 1) {
                    try {
                        CompletableFuture.delayedExecutor(
                            retryDelay * (1 << retry), 
                            TimeUnit.MILLISECONDS
                        ).execute(() -> {});
                    } catch (Exception e) {
                        System.out.println("Retry delay interrupted");
                    }
                }
            }
            
            if (!forwarded) {
                System.out.println("Server " + id + " could not forward ring election after " + maxRetries + " attempts");
            }
        });
        
        // The rest of the method continues in the CompletableFuture above
    }

    @Override
    public synchronized void announceCoordinator(int coordinatorId) throws RemoteException {
        this.coordinatorId = coordinatorId;
        System.out.println("Server " + id + " sets coordinator to " + coordinatorId);
    }

    @Override
    public void startElection(boolean useRing) throws RemoteException {
        if (!alive) {
            System.out.println("Server " + id + " is down; cannot start election.");
            return;
        }
        System.out.println("Server " + id + " starting " + (useRing ? "Ring" : "Bully") + " election.");
        if (useRing) {
            // Start ring election by sending an election message with origin = self and currentMax = self.id to neighbor
            // Forward by calling neighbor.receiveRingElection(originId, currentMax)
            try {
                ElectionService neighbor = allServers[neighborIndex];
                neighbor.receiveRingElection(id, id);
            } catch (RemoteException e) {
                System.out.println("Server " + id + " couldn't contact neighbor to start ring election. Trying Bully fallback.");
                new BullyElection().startElection(this, allServers);
            }
        } else {
            new BullyElection().startElection(this, allServers);
        }
    }

    // ---------- Helper methods for demo ----------
    public void setAllServers(ElectionService[] allServers) {
        this.allServers = allServers;
    }

    public void setNeighborIndex(int idx) {
        this.neighborIndex = idx;
    }

    public int getCoordinatorId() {
        return coordinatorId;
    }

    public void crash() {
        System.out.println("Server " + id + " is crashing (simulated).");
        alive = false;
    }

    public void revive() {
        System.out.println("Server " + id + " revived.");
        alive = true;
    }

    @Override
    public String toString() {
        return "AuctionServer{" + "id=" + id + ", name='" + name + '\'' + ", coordinator=" + coordinatorId + '}';
    }
}
