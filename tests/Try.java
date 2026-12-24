package mx.punto;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
import java.util.ArrayList;
import static mx.punto.Paper.*;

/** Disposable mouse trial. Same Rust input, page model and art, Java2D screen. */
public final class Try extends JPanel {
    final Check art=new Check();
    final ArrayList<Ink.Page> book=new ArrayList<>();
    int index;
    boolean eraser;
    float zoom=1,lastX,lastY;
    final java.util.BitSet hidden=new java.util.BitSet();
    final ArrayList<Viewport> cameras=new ArrayList<>();
    int ox, oy;
    Ink stroke;
    Ink.Page page(){return book.get(index);}
    void redraw() {
        art.draw(page());
        art.bar(page(),eraser,index+1,book.size(),false);
        art.start(art.pen);
        repaint();
    }
    void choose(int id) {
        switch(id){
            case PEN: eraser=false;break;
            case RUBBER: eraser=true;break;
            case UNDO: page().undo();break;
            case REDO: page().redo();break;
            case TRASH:
                if(JOptionPane.showConfirmDialog(this,"Move current scratch note to Trash?",
                        "Punto",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION){
                    hidden.set(index);
                    int available=hidden.nextClearBit(0);
                    if(available>=book.size())choose(PLUS);else open(available);
                }return;
            case NOTES:
                JPopupMenu menu=new JPopupMenu();
                for(int i=0;i<book.size();i++){
                    final int idChosen=i;
                    menu.add((hidden.get(i)?"Restore note ":"Note ")+(i+1)).addActionListener(e->{hidden.clear(idChosen);open(idChosen);});
                }
                menu.show(this,ox+(int)(X[NOTES]*zoom),oy+(int)(BAR*zoom));return;
            case PLUS:
                Ink.Page n=new Ink.Page();n.grid=page().grid;book.add(n);cameras.add(new Viewport());open(book.size()-1);return;
            case PLAIN:case DOTS:case SQUARE:page().grid=id-PLAIN;break;
            default:return;
        }
        redraw();
    }
    void open(int id){
        cameras.get(index).copy(art.view);index=id;art.view.copy(cameras.get(index));redraw();
    }
    void sample(MouseEvent e,boolean end){
        if(stroke==null)return;
        float x=(e.getX()-ox)/zoom,y=(e.getY()-oy)/zoom-BAR;
        if(stroke.targets!=null){
            if(page().eraseNearby(stroke,art.view,lastX,lastY,x,y,19))redraw();
            lastX=x;lastY=y;
        }else if(stroke.input(x,y,0.62f,end))
            art.segment(stroke,stroke.size-1);
        if(end){page().commit(stroke);stroke=null;redraw();}
        else repaint();
    }
    Try() {
        setBackground(new Color(0xe7e7e7));
        book.add(new Ink.Page());cameras.add(new Viewport());
        addMouseWheelListener(e->{
            if(stroke!=null)return;
            float travel=e.getWheelRotation()*120;
            art.view.navigate(page(),art.view.left+(e.isShiftDown()?travel:0),
                    art.view.top+(e.isShiftDown()?0:travel));
            redraw();
        });
        redraw();
        MouseAdapter input=new MouseAdapter(){
            public void mousePressed(MouseEvent e){
                float x=(e.getX()-ox)/zoom,y=(e.getY()-oy)/zoom;
                if(x<0 || x>=W || y<0 || y>=Check.H)return;
                if(y<BAR){choose(tool(x,y));return;}
                lastX=x;lastY=y-BAR;
                stroke=(eraser||SwingUtilities.isRightMouseButton(e))?Ink.erase():new Ink(false,art.view);
                if(stroke.targets!=null)page().prepareErase(art.view,Check.H-BAR);
                sample(e,false);
            }
            public void mouseDragged(MouseEvent e){sample(e,false);}
            public void mouseReleased(MouseEvent e){sample(e,true);}
        };
        addMouseListener(input);addMouseMotionListener(input);
    }
    @Override protected void paintComponent(Graphics original){
        super.paintComponent(original);
        Graphics2D g=(Graphics2D)original.create();
        zoom=Math.min(getWidth()/(float)W,getHeight()/(float)Check.H);
        ox=(int)((getWidth()-W*zoom)/2);oy=(int)((getHeight()-Check.H*zoom)/2);
        g.translate(ox,oy);g.scale(zoom,zoom);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(art.front,0,0,null);
        g.drawImage(art.sheet,0,BAR,null);g.drawImage(art.pen,0,BAR,null);g.dispose();
    }
    public static void main(String[] args){
        SwingUtilities.invokeLater(()->{
            JFrame f=new JFrame("Punto   /   Scratch preview   /   Unsaved");
            f.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
            int h=(int)(GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().height*0.86);
            Try canvas=new Try();canvas.setPreferredSize(new Dimension(h*3/4,h));
            f.setContentPane(canvas);f.pack();f.setLocationRelativeTo(null);f.setVisible(true);
        });
    }
}
