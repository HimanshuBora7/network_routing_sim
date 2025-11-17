import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Line2D;
import java.util.*;
import java.util.List;

/**
 * NetworkRoutingSimulator
 * A single-file Java Swing application to simulate Link State and Distance Vector routing.
 */
public class NetworkRoutingSimulator extends JFrame {

    // --- Data Models ---
    static class Node {
        String id;
        int x, y;
        // For graphical selection
        static final int RADIUS = 40;

        public Node(String id, int x, int y) {
            this.id = id;
            this.x = x;
            this.y = y;
        }

        public Point getCenter() {
            return new Point(x, y);
        }

        public boolean contains(Point p) {
            return p.distance(x, y) <= RADIUS;
        }
    }

    static class Link {
        Node source;
        Node destination;
        int cost;

        public Link(Node s, Node d, int cost) {
            this.source = s;
            this.destination = d;
            this.cost = cost;
        }

        // Check if a point is near the line (for selection)
        public boolean contains(Point p) {
            Line2D line = new Line2D.Double(source.x, source.y, destination.x, destination.y);
            return line.ptSegDist(p) < 5;
        }
    }

    static class RoutingEntry {
        String destination;
        String nextHop;
        int cost;

        public RoutingEntry(String dest, String hop, int c) {
            this.destination = dest;
            this.nextHop = hop;
            this.cost = c;
        }
    }

    // --- State Management ---
    private List<Node> nodes = new ArrayList<>();
    private List<Link> links = new ArrayList<>();

    private enum Mode { SELECT_MOVE, ADD_NODE, ADD_LINK }
    private Mode currentMode = Mode.SELECT_MOVE;

    private Node selectedNode = null;
    private Node linkSourceNode = null; // Temp storage for linking
    private Link selectedLink = null;

    // --- GUI Components ---
    private GraphPanel graphPanel;
    private JTextArea logArea;
    private JTable routingTableDisplay;
    private DefaultTableModel tableModel;
    private JTextField costField;
    private JLabel selectedInfoLabel;

    public NetworkRoutingSimulator() {
        setTitle("Interactive Network Routing Simulator");
        setSize(1200, 800);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        // 1. Setup Panels
        JPanel leftPanel = createLeftPanel();
        JPanel rightPanel = createRightPanel();
        graphPanel = new GraphPanel();

        add(leftPanel, BorderLayout.WEST);
        add(graphPanel, BorderLayout.CENTER);
        add(rightPanel, BorderLayout.EAST);

        // Add initial instructions
        log("Welcome to Network Simulator.");
        log("1. Add Routers using the 'Add Router' button.");
        log("2. Connect them with 'Add Link'.");
        log("3. Select a link to change its cost.");
        log("4. Run algorithms to see routing tables.");
    }

    private JPanel createLeftPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(10, 10, 10, 10));
        panel.setPreferredSize(new Dimension(300, 0));
        panel.setBackground(new Color(230, 230, 240));

        JLabel header = new JLabel("ACTIONS");
        header.setFont(new Font("Arial", Font.BOLD, 14));
        header.setAlignmentX(Component.CENTER_ALIGNMENT);

        JButton btnMove = new JButton("Select / Move");
        JButton btnAddNode = new JButton("Add Router");
        JButton btnAddLink = new JButton("Add Link");
        JButton btnClear = new JButton("Clear Topology");

        JSeparator sep = new JSeparator();
        sep.setMaximumSize(new Dimension(150, 10));

        JLabel algoHeader = new JLabel("ALGORITHMS");
        algoHeader.setFont(new Font("Arial", Font.BOLD, 14));
        algoHeader.setAlignmentX(Component.CENTER_ALIGNMENT);

        JButton btnLinkState = new JButton("Link State (LS)");
        JButton btnDistVector = new JButton("Dist. Vector (DV)");

        // Styling
        Component[] comps = {header, Box.createVerticalStrut(10), btnMove, btnAddNode, btnAddLink, btnClear,
                Box.createVerticalStrut(20), sep, Box.createVerticalStrut(10), algoHeader,
                Box.createVerticalStrut(10), btnLinkState, btnDistVector};

        for (Component c : comps) {
            if (c instanceof JButton) {
                ((JButton) c).setAlignmentX(Component.CENTER_ALIGNMENT);
                ((JButton) c).setMaximumSize(new Dimension(260, 35));
                ((JButton) c).setFocusPainted(false);
            }
            panel.add(c);
            panel.add(Box.createVerticalStrut(5));
        }

        // Listeners
        btnMove.addActionListener(e -> setMode(Mode.SELECT_MOVE));
        btnAddNode.addActionListener(e -> setMode(Mode.ADD_NODE));
        btnAddLink.addActionListener(e -> {
            setMode(Mode.ADD_LINK);
            linkSourceNode = null; // reset
            log("Select Source Router, then Destination Router.");
        });
        btnClear.addActionListener(e -> {
            nodes.clear();
            links.clear();
            selectedNode = null;
            selectedLink = null;
            log("Topology cleared.");
            graphPanel.repaint();
            updateRightPanel();
        });

        btnLinkState.addActionListener(e -> runLinkState());
        btnDistVector.addActionListener(e -> runDistanceVector());

        return panel;
    }

    private JPanel createRightPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setPreferredSize(new Dimension(800, 0));
        panel.setBorder(new EmptyBorder(10, 90, 10, 10));

        // --- Top: Inputs ---
        JPanel inputPanel = new JPanel(new GridLayout(4, 1, 5, 5));
        inputPanel.setBorder(BorderFactory.createTitledBorder("Properties"));

        selectedInfoLabel = new JLabel("No selection");
        JPanel costPanel = new JPanel(new BorderLayout());
        costPanel.add(new JLabel("Link Cost: "), BorderLayout.WEST);
        costField = new JTextField();
        costField.setEnabled(false);
        costField.addActionListener(e -> updateLinkCost());
        costPanel.add(costField, BorderLayout.CENTER);

        inputPanel.add(selectedInfoLabel);
        inputPanel.add(costPanel);

        // --- Middle: Routing Table ---
        String[] columns = {"Destination", "Next Hop", "Total Cost"};
        tableModel = new DefaultTableModel(columns, 0);
        routingTableDisplay = new JTable(tableModel);
        JScrollPane tableScroll = new JScrollPane(routingTableDisplay);
        tableScroll.setBorder(BorderFactory.createTitledBorder("Routing Table"));

        // --- Bottom: Logs ---
        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font("", Font.PLAIN, 24));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createTitledBorder("Simulation Log"));
        logScroll.setPreferredSize(new Dimension(400, 300));

        panel.add(inputPanel, BorderLayout.NORTH);
        panel.add(tableScroll, BorderLayout.CENTER);
        panel.add(logScroll, BorderLayout.SOUTH);

        return panel;
    }

    private void setMode(Mode m) {
        currentMode = m;
        linkSourceNode = null;
        log("Mode changed to: " + m);
        graphPanel.repaint();
    }

    private void log(String msg) {
        logArea.append("> " + msg + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private void updateLinkCost() {
        if (selectedLink != null) {
            try {
                int newCost = Integer.parseInt(costField.getText());
                if (newCost < 0) throw new NumberFormatException();
                selectedLink.cost = newCost;
                log("Updated link cost to " + newCost);
                graphPanel.repaint();
            } catch (NumberFormatException ex) {
                log("Error: Cost must be a positive integer.");
            }
        }
    }

    private void updateRightPanel() {
        if (selectedNode != null) {
            selectedInfoLabel.setText("Router Selected: " + selectedNode.id);
            costField.setText("");
            costField.setEnabled(false);
            // Clear table if just selecting, user must run algo to see data
            // Or, if we want persistence, we'd store tables in Nodes.
            // For simplicity, we leave the table as is until algorithm runs.
        } else if (selectedLink != null) {
            selectedInfoLabel.setText("Link: " + selectedLink.source.id + " <-> " + selectedLink.destination.id);
            costField.setText(String.valueOf(selectedLink.cost));
            costField.setEnabled(true);
        } else {
            selectedInfoLabel.setText("No Selection");
            costField.setText("");
            costField.setEnabled(false);
        }
    }

    // --- Algorithms ---

    private void runLinkState() {
        if (selectedNode == null) {
            JOptionPane.showMessageDialog(this, "Select a Source Router first!");
            return;
        }

        log("\n--- Running Link State (Dijkstra) from " + selectedNode.id + " ---");

        // 1. Init
        Map<Node, Integer> dist = new HashMap<>();
        Map<Node, Node> prev = new HashMap<>();
        PriorityQueue<Node> pq = new PriorityQueue<>(Comparator.comparingInt(dist::get));

        for (Node n : nodes) {
            dist.put(n, Integer.MAX_VALUE);
            prev.put(n, null);
        }
        dist.put(selectedNode, 0);
        pq.add(selectedNode);

        Set<Node> visited = new HashSet<>();

        while (!pq.isEmpty()) {
            Node u = pq.poll();
            visited.add(u);

            // Find neighbors
            for (Link l : links) {
                Node v = null;
                if (l.source == u) v = l.destination;
                else if (l.destination == u) v = l.source;

                if (v != null && !visited.contains(v)) {
                    int alt = dist.get(u) + l.cost;
                    if (alt < dist.get(v)) {
                        dist.put(v, alt);
                        prev.put(v, u);
                        pq.remove(v);
                        pq.add(v);
                        log("Update: Path to " + v.id + " via " + u.id + " cost: " + alt);
                    }
                }
            }
        }

        // Update GUI Table
        updateTableFromPrevMap(prev, dist);
    }

    private void runDistanceVector() {
        log("\n--- Running Distance Vector (Bellman-Ford Style) ---");

        // We simulate the global convergence.
        // In a real network, each node holds a table. Here we calculate the table for the SELECTED node
        // based on global knowledge, or simulated steps.

        if (selectedNode == null) {
            JOptionPane.showMessageDialog(this, "Select a Node to view its final DV Table.");
            return;
        }

        // Step 1: Initialize Distance Vector for ALL nodes
        Map<Node, Map<Node, Integer>> vectors = new HashMap<>();
        Map<Node, Map<Node, Node>> nextHops = new HashMap<>(); // Store next hop

        for (Node n : nodes) {
            vectors.put(n, new HashMap<>());
            nextHops.put(n, new HashMap<>());
            for (Node target : nodes) {
                if (n == target) {
                    vectors.get(n).put(target, 0);
                    nextHops.get(n).put(target, n); // Self
                } else {
                    vectors.get(n).put(target, 99999); // Infinity
                    nextHops.get(n).put(target, null);
                }
            }
        }

        // Step 2: Iterative Relaxation (Simulating Message Exchange)
        boolean changed = true;
        int iterations = 0;
        while (changed && iterations < nodes.size() + 2) {
            changed = false;
            iterations++;
            log("Iteration " + iterations + "...");

            // For every node u
            for (Node u : nodes) {
                // Check neighbors v
                for (Link l : links) {
                    Node v = (l.source == u) ? l.destination : (l.destination == u ? l.source : null);
                    if (v == null) continue;

                    // Bellman-Ford update: D(u, target) = min( c(u,v) + D(v, target) )
                    for (Node target : nodes) {
                        int currentCost = vectors.get(u).get(target);
                        int neighborCostToTarget = vectors.get(v).get(target);

                        if (neighborCostToTarget != 99999) {
                            int newCost = l.cost + neighborCostToTarget;
                            if (newCost < currentCost) {
                                vectors.get(u).put(target, newCost);
                                nextHops.get(u).put(target, v); // Next hop is v
                                changed = true;
                                // Only log updates relevant to selected node to reduce spam
                                if (u == selectedNode) {
                                    log("Node " + u.id + " updates path to " + target.id + " via " + v.id + " (Cost: " + newCost + ")");
                                }
                            }
                        }
                    }
                }
            }
        }

        // Display table for selected node
        tableModel.setRowCount(0); // Clear
        Map<Node, Integer> myVector = vectors.get(selectedNode);
        Map<Node, Node> myHops = nextHops.get(selectedNode);

        for (Node target : nodes) {
            if (target == selectedNode) continue;
            int c = myVector.get(target);
            Node hop = myHops.get(target);
            String costStr = (c >= 99999) ? "Inf" : String.valueOf(c);
            String hopStr = (hop == null) ? "-" : hop.id;
            tableModel.addRow(new Object[]{target.id, hopStr, costStr});
        }
        log("Convergence reached in " + iterations + " iterations.");
    }

    // Helper to reconstruct path for Link State display
    private void updateTableFromPrevMap(Map<Node, Node> prev, Map<Node, Integer> dist) {
        tableModel.setRowCount(0);
        for (Node target : nodes) {
            if (target == selectedNode) continue;

            int c = dist.get(target);
            String costStr = (c == Integer.MAX_VALUE) ? "Unreachable" : String.valueOf(c);

            // Find Next Hop by backtracking
            String nextHopStr = "-";
            if (c != Integer.MAX_VALUE) {
                Node curr = target;
                // Backtrack until we find the node directly connected to Source
                while (prev.get(curr) != null && prev.get(curr) != selectedNode) {
                    curr = prev.get(curr);
                }
                nextHopStr = (curr != null) ? curr.id : "-";
            }

            tableModel.addRow(new Object[]{target.id, nextHopStr, costStr});
        }
    }

    // --- Custom Graph Panel ---
    class GraphPanel extends JPanel {
        public GraphPanel() {
            setBackground(Color.WHITE);
            MouseAdapter ma = new MouseHandler();
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // Draw Links
            for (Link l : links) {
                g2.setColor(l == selectedLink ? Color.RED : Color.BLACK);
                g2.setStroke(new BasicStroke(2));
                g2.drawLine(l.source.x, l.source.y, l.destination.x, l.destination.y);

                // Draw Weight
                // Draw Weight
                int midX = (l.source.x + l.destination.x) / 2;
                int midY = (l.source.y + l.destination.y) / 2;

                g2.setColor(Color.BLUE);

                // 1. DEFINE A LARGER BOX SIZE
                int boxWidth = 50;
                int boxHeight = 50;

                // 2. DRAW THE LARGER BOX
                g2.fillRect(midX - (boxWidth / 2), midY - (boxHeight / 2), boxWidth, boxHeight);

                // 3. SET A LARGER FONT for the text
                Font weightFont = new Font("", Font.BOLD, 20);
                g2.setFont(weightFont);
                g2.setColor(Color.WHITE);

                // 4. GET FONT METRICS TO PERFECTLY CENTER THE TEXT
                String costStr = String.valueOf(l.cost);
                FontMetrics fm = g2.getFontMetrics();
                int textWidth = fm.stringWidth(costStr);
                int textHeight = fm.getAscent();

                // 5. DRAW TEXT CENTERED in the new box
                int textX = midX - (textWidth / 2);
                int textY = midY - (boxHeight / 2) + ((boxHeight - textHeight) / 2) + textHeight;
                g2.drawString(costStr, textX, textY);

                // 6. RESET FONT to default for other drawing
                g2.setFont(new Font("SansSerif", Font.PLAIN, 16));

            }

            // Draw Temporary Link Line
            if (currentMode == Mode.ADD_LINK && linkSourceNode != null) {
                Point p = getMousePosition();
                if (p != null) {
                    g2.setColor(Color.GRAY);
                    g2.setStroke(new BasicStroke(1, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[]{9}, 0));
                    g2.drawLine(linkSourceNode.x, linkSourceNode.y, p.x, p.y);
                }
            }

            // Draw Nodes
            for (Node n : nodes) {
                if (n == selectedNode) g2.setColor(new Color(255, 100, 100)); // Redish for selected
                else if (n == linkSourceNode) g2.setColor(Color.CYAN); // Cyan for linking source
                else g2.setColor(new Color(100, 149, 237)); // Cornflower Blue

                int r = Node.RADIUS;
                g2.fillOval(n.x - r, n.y - r, r * 2, r * 2);

                g2.setColor(Color.BLACK);
                g2.drawOval(n.x - r, n.y - r, r * 2, r * 2);

                // Draw ID
                g2.setColor(Color.WHITE);
                FontMetrics fm = g2.getFontMetrics();
                int textWidth = fm.stringWidth(n.id);
                g2.drawString(n.id, n.x - (textWidth / 2), n.y + 5);
            }
        }

        private class MouseHandler extends MouseAdapter {
            private boolean dragging = false;

            @Override
            public void mousePressed(MouseEvent e) {
                Point p = e.getPoint();
                Node clickedNode = getNodeAt(p);

                if (currentMode == Mode.ADD_NODE) {
                    if (clickedNode == null) {
                        String newId = "R" + (nodes.size() + 1);
                        nodes.add(new Node(newId, p.x, p.y));
                        log("Added " + newId);
                        repaint();
                    }
                } else if (currentMode == Mode.ADD_LINK) {
                    if (clickedNode != null) {
                        if (linkSourceNode == null) {
                            linkSourceNode = clickedNode;
                            log("Source: " + clickedNode.id + ". Select destination.");
                        } else if (linkSourceNode != clickedNode) {
                            // Add link
                            // Check if exists
                            boolean exists = false;
                            for(Link l : links) {
                                if ((l.source == linkSourceNode && l.destination == clickedNode) ||
                                        (l.source == clickedNode && l.destination == linkSourceNode)) {
                                    exists = true; break;
                                }
                            }
                            if (!exists) {
                                links.add(new Link(linkSourceNode, clickedNode, 1)); // Default cost 1
                                log("Link added: " + linkSourceNode.id + " - " + clickedNode.id);
                                linkSourceNode = null; // Reset
                            } else {
                                log("Link already exists.");
                                linkSourceNode = null;
                            }
                        }
                        repaint();
                    }
                } else if (currentMode == Mode.SELECT_MOVE) {
                    if (clickedNode != null) {
                        selectedNode = clickedNode;
                        selectedLink = null;
                        dragging = true;
                        updateRightPanel();
                    } else {
                        // Check Links
                        selectedLink = getLinkAt(p);
                        if (selectedLink != null) {
                            selectedNode = null;
                            updateRightPanel();
                        }
                    }
                    repaint();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                dragging = false;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragging && selectedNode != null && currentMode == Mode.SELECT_MOVE) {
                    selectedNode.x = e.getX();
                    selectedNode.y = e.getY();
                    repaint();
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                // Repaint for dashed line in Add Link mode
                if (currentMode == Mode.ADD_LINK && linkSourceNode != null) {
                    repaint();
                }
            }
        }
    }

    // --- Utilities ---
    private Node getNodeAt(Point p) {
        for (Node n : nodes) {
            if (n.contains(p)) return n;
        }
        return null;
    }

    private Link getLinkAt(Point p) {
        for (Link l : links) {
            if (l.contains(p)) return l;
        }
        return null;
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        SwingUtilities.invokeLater(() -> {
            new NetworkRoutingSimulator().setVisible(true);
        });
    }
}