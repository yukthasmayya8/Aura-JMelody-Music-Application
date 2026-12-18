package aura.activity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Unlimited undo/redo for Sketch Studio (pure logic).
 *
 * <p>Every commit pushes an immutable snapshot of the op list onto the undo
 * stack and clears redo (new drawing invalidates the future). Ops themselves
 * are immutable records, so snapshots share their payloads — hundreds of
 * strokes cost only tiny list copies. {@code clear()} is itself undoable.
 */
public final class SketchHistory {

    private final List<SketchOp> ops = new ArrayList<>();
    private final Deque<List<SketchOp>> past = new ArrayDeque<>();
    private final Deque<List<SketchOp>> future = new ArrayDeque<>();

    /** Append an op; wipes the redo stack. */
    public void commit(SketchOp op) {
        if (op == null) return;
        past.push(List.copyOf(ops));
        ops.add(op);
        future.clear();
    }

    /** Step back one commit; false when there is nothing to undo. */
    public boolean undo() {
        if (past.isEmpty()) return false;
        future.push(List.copyOf(ops));
        ops.clear();
        ops.addAll(past.pop());
        return true;
    }

    /** Re-apply the most recently undone commit; false when nothing to redo. */
    public boolean redo() {
        if (future.isEmpty()) return false;
        past.push(List.copyOf(ops));
        ops.clear();
        ops.addAll(future.pop());
        return true;
    }

    /** Remove everything (undoable — undo brings the drawing back). */
    public void clear() {
        if (ops.isEmpty()) return;
        past.push(List.copyOf(ops));
        ops.clear();
        future.clear();
    }

    public List<SketchOp> ops() { return List.copyOf(ops); }

    public int size() { return ops.size(); }

    public boolean canUndo() { return !past.isEmpty(); }

    public boolean canRedo() { return !future.isEmpty(); }

    public boolean isEmpty() { return ops.isEmpty(); }
}
