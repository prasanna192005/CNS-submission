
import java.rmi.Naming;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;

public class ServerMain {
    public static void main(String[] args) {
        try {
            // Start local RMI registry on port 1099
            try {
                LocateRegistry.createRegistry(1099);
                System.out.println("RMI registry created on port 1099");
            } catch (Exception e) {
                System.out.println("RMI registry probably already running: " + e.getMessage());
            }

            // Create N servers
            int N = 3; // change to create more servers
            AuctionServer[] servers = new AuctionServer[N];
            ElectionService[] electionRefs = new ElectionService[N];

            for (int i = 0; i < N; i++) {
                int id = i + 1; // unique IDs 1..N
                String name = "AuctionService_" + id;
                servers[i] = new AuctionServer(id, name);
                electionRefs[i] = servers[i]; // same object implements ElectionService
            }

            // Set allServers and neighbor index (ring)
            for (int i = 0; i < N; i++) {
                servers[i].setAllServers(electionRefs);
                servers[i].setNeighborIndex((i + 1) % N);
            }

            // Bind each AuctionService in the RMI registry so clients can lookup them
            for (int i = 0; i < N; i++) {
                int id = i + 1;
                String auctionName = "//localhost/AuctionService_" + id;
                Naming.rebind(auctionName, servers[i]);
                System.out.println("Bound " + auctionName);
            }

            // Start initial election to choose coordinator
            System.out.println("Starting initial election to choose coordinator...");
            // Start from a random server to avoid always choosing the same coordinator
            int startServer = (int)(Math.random() * N);
            servers[startServer].startElection(true); // true for ring election
            
            // Wait briefly for election to complete
            Thread.sleep(1000);
            
            System.out.println("Demo servers started. You can run AuctionClient and target AuctionService_1.._" + N);

            // Keep main alive
            Thread.sleep(Long.MAX_VALUE);
        } catch (RemoteException e) {
            System.err.println("RMI error: " + e.getMessage());
            System.exit(1);
        } catch (InterruptedException e) {
            System.err.println("Server interrupted: " + e.getMessage());
            Thread.currentThread().interrupt();
            System.exit(1);
        } catch (Exception e) {
            System.err.println("Unexpected error: " + e.getMessage());
            System.exit(1);
        }
    }
}
