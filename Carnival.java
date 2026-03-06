import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;

public class Carnival
{
    //sim constants
    //1 ms = 1 simulated second
    static final long msPerSimSecond = 1L;

    //semaphores
    static Semaphore waitingAreaSem;
    static Semaphore[] gameLineSem = new Semaphore[3];
    static Semaphore[] gamePlayerSem = new Semaphore[3];
    static Semaphore prizeSem;

    //counters
    static int[] gameCount = new int[3];
    static int prizeCount = 0;

    //locks
    static ReentrantLock gameCountLock = new ReentrantLock(true);
    static ReentrantLock prizeLock = new ReentrantLock(true);

    //rng
    static Random rng = new Random();

    //customer record
    static class Customer extends Thread
    {
        final int id;
        
        //constructor
        Customer(int id)
        {
            this.id = id;
        }

        @Override
        public void run()
        {
            //customer arrival
            log("Customer " + id +" arrives at the carnival.");

            //if the waiting area is full, the customer leaves
            if(!waitingAreaSem.tryAcquire())
                log("Customer " + id + " leaves in frustration {waiting area full.}");
            
            log("Customer " + id + " enters the waiting area.");

            //game selection
            int gameIndex = rng.nextInt(3);
            boolean joinedGame = false;

            while(!joinedGame)
            {
                Semaphore lineSem = gameLineSem[gameIndex];

                //tries to get into a game
                if(lineSem.tryAcquire())
                {
                    //leaving the waiting area
                    waitingAreaSem.release();

                    //update game count
                    int count;
                    gameCountLock.lock();

                    try
                    {
                        gameCount[gameIndex]++;
                        count = gameCount[gameIndex];
                    }
                    finally
                    {
                        gameCountLock.unlock();
                    }

                    log("Customer " + id + " leaves waiting area and joins game " 
                    + (gameIndex + 1) + " (Game count: " + count + ")");

                    joinedGame = true;
                }
                else
                {
                    //game line was full
                    try
                    {
                        Thread.sleep(1 * msPerSimSecond);
                    }
                    catch(InterruptedException e)
                    {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    gameIndex = rng.nextInt(3);
                }
            }
            
            //play the game
            try
            {
                gamePlayerSem[gameIndex].acquire();
            }
            catch(InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }

            log("Customer " + id + " enters Game " + (gameIndex + 1));
            sleepUniformAround10();
            log("Customer " + id + " leaves Game " + (gameIndex + 1));

            //decrease current game occupancy
            gameCountLock.lock();
            try
            {
                gameCount[gameIndex]--;
            }
            finally
            {
                gameCountLock.unlock();
            }

            //free the game and line
            gamePlayerSem[gameIndex].release();
            gameLineSem[gameIndex].release();

            //prize area
            try
            {
                prizeSem.acquire();
            }
            catch(InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }

            //increment the live prize counter
            int localPrizeCount;
            prizeLock.lock();

            try
            {
                prizeCount++;
                localPrizeCount = prizeCount;
            }
            finally
            {
                prizeLock.unlock();
            }

            log("Customer " + id + " enters the prize teller lane (Prize teller count: " + localPrizeCount + ")");

            //simulate prize exchange time
            sleepUniformAround10();

            //leaving prize area
            prizeLock.lock();
            try
            {
                log("Customer " + id + " leaves the prize teller lane.");
                prizeCount--;
            }
            finally
            {
                prizeLock.unlock();
            }

            prizeSem.release();

            log("Customer " + id + " exits the carnival.");
        }
    }

    //helper method that randomly sleeps between 0 and 20, with an average of 10
    static void sleepUniformAround10()
    {
        int max = 20;
        int delay = rng.nextInt(max + 1);
        try
        {
            Thread.sleep(delay * msPerSimSecond);
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
    }

    //Generator class to handle the generation of customers
    static class Generator extends Thread 
    {
        //variables
        final int count;
        final long startMS;
        final long deadlineMS;
        final Random rng = new Random();
        final List<Customer> customers;

        //constructor
        Generator(int count, long startMS, long deadlineMS, List<Customer> customers) 
        {
            this.count = count; 
            this.startMS = startMS; 
            this.deadlineMS = deadlineMS;
            this.customers = customers;
        }

        //run method, generates customers
        @Override
        public void run()
        {
            for(int i = 0; i < count; i++)
            {
                long now = System.currentTimeMillis();

                //stop generating after time is up
                if(now - startMS >=  deadlineMS)
                    break;

                Customer c = new Customer(i);
                customers.add(c);
                c.start();

                //random arrival gap (0-3)ms
                int gap = rng.nextInt(4);
                try
                {
                    Thread.sleep(gap * msPerSimSecond);
                }
                catch(InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    //simple output method
    static void log(String s) { System.out.println(s); }

    //main: parses args, starts threads
    public static void main(String[] args) 
    {
        // Default values
        int timeUnits = 200;
        int numCustomers = 100;
        int gameLineMax = 5;
        int waitAreaMax = 50;
        
        //parse arguments
        if (args.length == 4) 
        {
            timeUnits     = parseInt(args[0]);
            numCustomers  = parseInt(args[1]);
            gameLineMax   = parseInt(args[2]);
            waitAreaMax   = parseInt(args[3]);
        }
        else if (args.length !=0) 
        {
            System.out.println("Usage: java CarnivalSimulator <simulation time> <number of customers> <game line max> <waot area max>");
            return;
        } 
        else 
            System.out.println("Using defaults.");
            
        System.out.println("Simulation time = " + timeUnits + ", number of customers = " + numCustomers + ", game line max = " + gameLineMax + ", wait area max = " + waitAreaMax);

        if (timeUnits < 0 || numCustomers < 0 || gameLineMax < 0 || waitAreaMax < 0)
            System.out.println("All arguments must be positive integers.");

        //intializing semaphores    
        waitingAreaSem = new Semaphore(gameLineMax, true);

        for(int i = 0; i < 3; i++)
        {
            gameLineSem[i] = new Semaphore(gameLineMax, true);
            gamePlayerSem[i] = new Semaphore(gameLineMax, true);
            gameCount[i] = 0;
        }

        prizeSem = new Semaphore(10, true);

        //starts and deadline times
        long startMS      = System.currentTimeMillis();
        long deadlineMS   = timeUnits * msPerSimSecond;

        List<Customer> customers = new ArrayList();
        
        //Generator
        Generator gen = new Generator(numCustomers, startMS, deadlineMS, customers);
        gen.start();

        //wait until generator is done
        try
        {
            gen.join();
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
        

        log("The carnival is now closed to new customers.");

        //wait for all generated customers to finish
        for(Customer c : customers)
        {
            try
            {
                c.join();
            }
            catch(InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }
        }
    }

    //parsing method
    private static int parseInt(String s) 
    {
        try 
        { 
            return Integer.parseInt(s.trim()); 
        }
        catch (Exception e) 
        {
            return -1; 
        }
    }
}