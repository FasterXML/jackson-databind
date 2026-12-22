package tools.jackson.databind.jsontype;

import java.io.Serial;
import java.util.Objects;

/**
 * Simple container class for types with optional logical name, used
 * as external identifier
 */
public final class NamedType implements java.io.Serializable
{
    @Serial
    private static final long serialVersionUID = 1L;

    protected final Class<?> _class;
    protected int _hashCode;

    protected String _name;

    public NamedType(Class<?> c) { this(c, null); }

    public NamedType(Class<?> c, String name) {
        _class = c;
        setName(name);
    }

    public Class<?> getType() { return _class; }
    public String getName() { return _name; }
    public void setName(String name) {
        _name = (name == null || name.isEmpty()) ? null : name;
        // [databind#6656]: hash code must follow name, as `equals()` compares it
        _hashCode = _class.getName().hashCode() + ((_name == null) ? 0 : _name.hashCode());
    }

    public boolean hasName() { return _name != null; }

    /**
     * Equality is defined based on class and name
     */
    @Override
    public boolean equals(Object o) {
        if (o == this) return true;
        if (o == null) return false;
        if (o.getClass() != getClass()) return false;
        NamedType other = (NamedType)o;
        return (_class == other._class)
                && Objects.equals(_name, other._name);
    }

    @Override
    public int hashCode() { return _hashCode; }

    @Override
    public String toString() {
    	return "[NamedType, class "+_class.getName()+", name: "
    	        +(_name == null ? "null" :("'"+_name+"'"))+"]";
    }
}
