package com.fasterxml.jackson.databind.node;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.fasterxml.jackson.core.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.util.RawValue;

/**
 * This intermediate base class is used for all container nodes,
 * specifically, array and object nodes.
 */
public abstract class ContainerNode<T extends ContainerNode<T>>
    extends BaseJsonNode
    implements JsonNodeCreator
{
    private static final long serialVersionUID = 1L;

    /**
     * We will keep a reference to the Object (usually TreeMapper)
     * that can construct instances of nodes to add to this container
     * node.
     */
    protected final JsonNodeFactory _nodeFactory;

    protected ContainerNode(JsonNodeFactory nc) {
        _nodeFactory = nc;
    }

    protected ContainerNode() { _nodeFactory = null; } // only for JDK ser

    // all containers are mutable: can't define:
//    @Override public abstract <T extends JsonNode> T deepCopy();

    @Override
    public abstract JsonToken asToken();

    @Override
    public String asText() { return ""; }

    /*
    /**********************************************************
    /* Methods reset as abstract to force real implementation
    /**********************************************************
     */

    @Override
    public abstract int size();

    @Override
    public abstract JsonNode get(int index);

    @Override
    public abstract JsonNode get(String fieldName);

    // Both ArrayNode and ObjectNode must re-implement
    @Override // @since 2.19
    public abstract Stream<JsonNode> valueStream();

    @Override
    protected abstract ObjectNode _withObject(JsonPointer origPtr,
            JsonPointer currentPtr,
            OverwriteMode overwriteMode, boolean preferIndex);

    /**
     * Shared implementation of {@code _withObject()} and {@code _withArray()}
     * for {@link ObjectNode} and {@link ArrayNode}: iterative (not recursive)
     * to avoid {@link StackOverflowError} with very deep pointers (and trees).
     *<p>
     * Only plain {@link ObjectNode}s and {@link ArrayNode}s are traversed iteratively:
     * for sub-classes, their (possibly overridden) {@code _withObject()},
     * {@code _withArray()} and {@code _withXxxAddTailXxx()} methods are called.
     *
     * @return {@link ObjectNode} (if {@code wantArray} is {@code false}) or
     *    {@link ArrayNode} (if {@code true}) matching {@code currentPtr},
     *    or {@code null} if this node cannot contain one (caller to replace)
     */
    final ContainerNode<?> _withXxx(JsonPointer origPtr, JsonPointer currentPtr,
            OverwriteMode overwriteMode, boolean preferIndex, boolean wantArray)
    {
        ContainerNode<?> parent = null;
        JsonPointer parentPtr = null;
        BaseJsonNode curr = this;
        JsonPointer ptr = currentPtr;
        ContainerNode<?> result;
        // (note: `this` is always handled here, as we are called from its method)
        boolean first = true;

        while (true) {
            if (first || _isPlainContainer(curr)) {
                final ContainerNode<?> cn = (ContainerNode<?>) curr;
                if (ptr.matches()) {
                    result = (cn.isArray() == wantArray) ? cn : null;
                    break;
                }
                // If there's a path, follow it
                JsonNode n = cn._at(ptr);
                if (n instanceof BaseJsonNode) {
                    parent = cn;
                    parentPtr = ptr;
                    curr = (BaseJsonNode) n;
                    ptr = ptr.tail();
                    first = false;
                    continue;
                }
                // If not, construct it
                result = _dispatchAddTail(cn, ptr, preferIndex, wantArray);
            } else { // non-containers, sub-classes: call (possibly overridden) method
                result = wantArray
                        ? curr._withArray(origPtr, ptr, overwriteMode, preferIndex)
                        : curr._withObject(origPtr, ptr, overwriteMode, preferIndex);
            }
            break;
        }
        if ((result == null) && (parent != null)) {
            // Could not use the node at path: must replace it, if allowed to
            parent._withXxxVerifyReplace(origPtr, parentPtr, overwriteMode, preferIndex, curr);
            result = _dispatchAddTail(parent, parentPtr, preferIndex, wantArray);
        }
        return result;
    }

    /**
     * Helper method for constructing path of new container nodes for
     * remaining {@code tail} of a pointer, starting from this node:
     * iterative (not recursive) to avoid {@link StackOverflowError} with
     * very deep pointers.
     *
     * @return Last {@link ObjectNode} (if {@code wantArray} is {@code false}) or
     *    {@link ArrayNode} (if {@code true}) constructed; or {@code null}
     *    if the first segment cannot be used with this {@link ArrayNode}
     */
    final ContainerNode<?> _withXxxAddTail(JsonPointer tail, boolean preferIndex,
            boolean wantArray)
    {
        ContainerNode<?> curr = this;
        while (true) {
            // Sub-classes may override construction: if so, delegate
            if ((curr != this) && !_isPlainContainer(curr)) {
                return _dispatchAddTail(curr, tail, preferIndex, wantArray);
            }
            final JsonPointer next = tail.tail();
            final boolean last = next.matches();
            // Do we want Array or Object
            final boolean makeArray = last ? wantArray
                    : (preferIndex && next.mayMatchElement());
            final ContainerNode<?> child;
            if (curr instanceof ObjectNode) {
                final ObjectNode on = (ObjectNode) curr;
                final String propName = tail.getMatchingProperty();
                child = makeArray ? on.putArray(propName) : on.putObject(propName);
            } else {
                final ArrayNode an = (ArrayNode) curr;
                final int index = tail.getMatchingIndex();
                if (index < 0) {
                    return null;
                }
                child = makeArray ? an.arrayNode() : an.objectNode();
                an._withXxxSetArrayElement(index, child);
            }
            // Did we complete traversal? If so, we got our result
            if (last) {
                return child;
            }
            curr = child;
            tail = next;
        }
    }

    // Dispatch to (possibly overridden) `ObjectNode`/`ArrayNode` method for
    // constructing path for remaining `tail`
    private static ContainerNode<?> _dispatchAddTail(ContainerNode<?> node,
            JsonPointer tail, boolean preferIndex, boolean wantArray)
    {
        if (node instanceof ObjectNode) {
            final ObjectNode on = (ObjectNode) node;
            return wantArray ? on._withArrayAddTailProperty(tail, preferIndex)
                    : on._withObjectAddTailProperty(tail, preferIndex);
        }
        final ArrayNode an = (ArrayNode) node;
        return wantArray ? an._withArrayAddTailElement(tail, preferIndex)
                : an._withObjectAddTailElement(tail, preferIndex);
    }

    // Whether node is plain `ObjectNode`/`ArrayNode` (not sub-class) that
    // can be handled iteratively
    private static boolean _isPlainContainer(JsonNode n) {
        final Class<?> cls = n.getClass();
        return (cls == ObjectNode.class) || (cls == ArrayNode.class);
    }

    /*
    /**********************************************************
    /* JsonNodeCreator implementation, Enumerated/singleton types
    /**********************************************************
     */

    @Override
    public final BooleanNode booleanNode(boolean v) { return _nodeFactory.booleanNode(v); }

    public JsonNode missingNode() {
        return _nodeFactory.missingNode();
    }

    @Override
    public final NullNode nullNode() { return _nodeFactory.nullNode(); }

    /*
    /**********************************************************
    /* JsonNodeCreator implementation, just dispatch to real creator
    /**********************************************************
     */

    /**
     * Factory method that constructs and returns an empty {@link ArrayNode}
     * Construction is done using registered {@link JsonNodeFactory}.
     */
    @Override
    public final ArrayNode arrayNode() { return _nodeFactory.arrayNode(); }

    /**
     * Factory method that constructs and returns an {@link ArrayNode} with an initial capacity
     * Construction is done using registered {@link JsonNodeFactory}
     * @param capacity the initial capacity of the ArrayNode
     */
    @Override
    public final ArrayNode arrayNode(int capacity) { return _nodeFactory.arrayNode(capacity); }

    /**
     * Factory method that constructs and returns an empty {@link ObjectNode}
     * Construction is done using registered {@link JsonNodeFactory}.
     */
    @Override
    public final ObjectNode objectNode() { return _nodeFactory.objectNode(); }

    @Override
    public final NumericNode numberNode(byte v) { return _nodeFactory.numberNode(v); }
    @Override
    public final NumericNode numberNode(short v) { return _nodeFactory.numberNode(v); }
    @Override
    public final NumericNode numberNode(int v) { return _nodeFactory.numberNode(v); }
    @Override
    public final NumericNode numberNode(long v) {
        return _nodeFactory.numberNode(v);
    }

    @Override
    public final NumericNode numberNode(float v) { return _nodeFactory.numberNode(v); }
    @Override
    public final NumericNode numberNode(double v) { return _nodeFactory.numberNode(v); }

    @Override
    public final ValueNode numberNode(BigInteger v) { return _nodeFactory.numberNode(v); }
    @Override
    public final ValueNode numberNode(BigDecimal v) { return (_nodeFactory.numberNode(v)); }

    @Override
    public final ValueNode numberNode(Byte v) { return _nodeFactory.numberNode(v); }
    @Override
    public final ValueNode numberNode(Short v) { return _nodeFactory.numberNode(v); }
    @Override
    public final ValueNode numberNode(Integer v) { return _nodeFactory.numberNode(v); }
    @Override
    public final ValueNode numberNode(Long v) { return _nodeFactory.numberNode(v); }

    @Override
    public final ValueNode numberNode(Float v) { return _nodeFactory.numberNode(v); }
    @Override
    public final ValueNode numberNode(Double v) { return _nodeFactory.numberNode(v); }

    @Override
    public final TextNode textNode(String text) { return _nodeFactory.textNode(text); }

    @Override
    public final BinaryNode binaryNode(byte[] data) { return _nodeFactory.binaryNode(data); }
    @Override
    public final BinaryNode binaryNode(byte[] data, int offset, int length) { return _nodeFactory.binaryNode(data, offset, length); }

    @Override
    public final ValueNode pojoNode(Object pojo) { return _nodeFactory.pojoNode(pojo); }

    @Override
    public final ValueNode rawValueNode(RawValue value) { return _nodeFactory.rawValueNode(value); }

    /*
    /**********************************************************
    /* Common mutators
    /**********************************************************
     */

    /**
     * Method for removing all children container has (if any)
     *
     * @return Container node itself (to allow method call chaining)
     */
    public abstract T removeAll();

    /**
     * Method for removing matching those children (value) nodes container has that
     * match given predicate.
     *
     * @param predicate Predicate to use for matching: anything matching will be removed
     *
     * @return Container node itself (to allow method call chaining)
     *
     * @since 2.19
     */
    public abstract T removeIf(Predicate<? super JsonNode> predicate);

    /**
     * Method for removing {@code null} children (value) nodes container has (that is,
     * children for which {@code isNull()} returns true).
     * Short-cut for:
     *<pre>
     *     removeIf(JsonNode::isNull);
     *</pre>
     *
     * @return Container node itself (to allow method call chaining)
     *
     * @since 2.19
     */
    public T removeNulls() {
        return removeIf(JsonNode::isNull);
    }
}
