import java.rmi.Naming;
import java.rmi.RemoteException;
import java.util.Scanner;

public class AuctionClient {
    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        AuctionService auction = null;
        String clientName = null;
        String lookupName = null;

        try {
            System.out.println("Enter server id to connect (e.g., 1): ");
            int serverId = sc.nextInt();
            lookupName = "//localhost/AuctionService_" + serverId;
            auction = (AuctionService) Naming.lookup(lookupName);
            clientName = "Client" + (int) (Math.random() * 1000);
            System.out.println("Connected to " + lookupName + " as " + clientName);
        } catch (Exception e) {
            System.err.println("Failed to connect to server: " + e.getMessage());
            sc.close();
            return;
        }

        while (true) {
            try {
                System.out.println("\n1. Bid  2. Status  3. Exit  4. Trigger Ring Election  5. Trigger Bully Election");
                int ch = sc.nextInt();
                
                switch (ch) {
                    case 1:
                        System.out.println("Amount: ");
                        int amt = sc.nextInt();
                        try {
                            auction.bid(clientName, amt);
                            System.out.println("Bid placed successfully");
                        } catch (RemoteException e) {
                            System.err.println("Failed to place bid: " + e.getMessage());
                        }
                        break;
                        
                    case 2:
                        try {
                            BidInfo highest = auction.getHighestBid();
                            if (highest != null) {
                                System.out.println("Highest Bidder: " + highest.getBidder() + " with " + highest.getAmount());
                            } else {
                                System.out.println("No bids yet.");
                            }
                        } catch (RemoteException e) {
                            System.err.println("Failed to get highest bid: " + e.getMessage());
                        }
                        break;
                        
                    case 3:
                        try {
                            auction.exit(clientName);
                            System.out.println("Exited successfully.");
                            sc.close();
                            return;
                        } catch (RemoteException e) {
                            System.err.println("Failed to exit cleanly: " + e.getMessage());
                            sc.close();
                            return;
                        }
                        
                    case 4:
                    case 5:
                        try {
                            ElectionService es = (ElectionService) Naming.lookup(lookupName);
                            es.startElection(ch == 4); // true for ring election, false for bully
                            System.out.println("Election started successfully");
                        } catch (Exception e) {
                            System.err.println("Failed to start election: " + e.getMessage());
                        }
                        break;
                        
                    default:
                        System.out.println("Invalid choice. Please enter a number between 1 and 5.");
                }
            } catch (Exception e) {
                System.err.println("An error occurred: " + e.getMessage());
                System.out.println("Please try again.");
            }
        }
    }
}
