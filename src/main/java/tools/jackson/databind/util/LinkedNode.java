package tools.jackson.databind.util;
import java.io.Serial;


import java.io.Serial;

/**
 * Node of a forward-only linked list.
 */
public final class LinkedNode<T>
    implements java.io.Serializable
{
    @Serial
    private static final long serialVersionUID = 3L;

    private final T value;

    private LinkedNode<T> next;

    public LinkedNode(T value, LinkedNode<T> next)
    {
        this.value = value;
        this.next = next;
    }

    public void linkNext(LinkedNode<T> n)
    {
        if (next != null) { // sanity check
            throw new IllegalStateException();
        }
        next = n;
    }

    public LinkedNode<T> next() { return next; }

    public T value() { return value; }

    /**
     * Convenience method that can be used to check if a linked list
     * with given head node (which may be null to indicate empty list)
     * contains given value.
     *<p>
     * NOTE: being linked list, method runs in O(N), i.e. inefficiently; to be only
     * used for short lists or if expected match is typically in the earlier nodes.
     *
     * @param <ST> Type argument that defines contents of the linked list parameter
     * @param node Head node of the linked list
     * @param value Value to look for
     * @return True if linked list contains the value, false otherwise
     */
    public static <ST> boolean contains(LinkedNode<ST> node, ST value)
    {
        while (node != null) {
            if (node.value() == value) {
                return true;
            }
            node = node.next();
        }
        return false;
    }
}
