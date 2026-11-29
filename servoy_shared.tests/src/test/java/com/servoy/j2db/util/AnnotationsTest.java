package com.servoy.j2db.util;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.j2db.documentation.ClientSupport;
import com.servoy.j2db.scripting.annotations.AnnotationManager;
import com.servoy.j2db.scripting.annotations.AnnotationManagerReflection;

/**
 * Unit tests for {@link AnnotationManager}.
 *
 * @author rgansevles
 *
 */
@SuppressWarnings({ "nls", "unused" })
public class AnnotationsTest
{
	@Retention(RetentionPolicy.RUNTIME)
	@Target({ ElementType.METHOD, ElementType.TYPE, ElementType.FIELD })
	public static @interface TestAnnotation
	{
		int value() default -1;
	}

	private static void assertTestAnnotationNull(Class< ? > class1)
	{
		assertNull(AnnotationManagerReflection.getInstance().getAnnotation(class1, TestAnnotation.class));
	}

	private static void assertTestAnnotation(int value, Class< ? > class1)
	{
		TestAnnotation annotation = AnnotationManagerReflection.getInstance().getAnnotation(class1, TestAnnotation.class);
		assertNotNull(annotation);
		assertEquals(value, annotation.value());
	}

	private static void assertTestAnnotationMethodNull(Class< ? > class1, String name, Class< ? >... parameterTypes) throws Exception
	{
		assertNull(AnnotationManagerReflection.getInstance().getAnnotation(class1.getMethod(name, parameterTypes), class1, TestAnnotation.class));
	}

	private static void assertTestAnnotationMethod(int value, Class< ? > class1, String name, Class< ? >... parameterTypes) throws Exception
	{
		TestAnnotation annotation = AnnotationManagerReflection.getInstance().getAnnotation(class1.getMethod(name, parameterTypes), class1,
			TestAnnotation.class);
		assertNotNull(annotation);
		assertEquals(value, annotation.value());
	}

	private static void assertTestAnnotationFieldNull(Class< ? > class1, String name) throws Exception
	{
		assertNull(AnnotationManagerReflection.getInstance().getAnnotation(class1.getField(name), TestAnnotation.class));
	}

	private static void assertTestAnnotationField(int value, Class< ? > class1, String name) throws Exception
	{
		TestAnnotation annotation = AnnotationManagerReflection.getInstance().getAnnotation(class1.getField(name), TestAnnotation.class);
		assertNotNull(annotation);
		assertEquals(value, annotation.value());
	}

	/**
	 * Annotation at class level, method and field inherits.
	 */
	@Test
	public void testClassAnnotationDefault() throws Exception
	{
		@TestAnnotation
		class TestClass
		{
			public int fld = 9;

			public void method1()
			{
			}
		}

		assertTestAnnotation(-1, TestClass.class);
		assertTestAnnotationMethod(-1, TestClass.class, "method1");
		assertTestAnnotationField(-1, TestClass.class, "fld");
	}

	/**
	 * Annotation at class level, method and field inherits, override default value.
	 */
	@Test
	public void testClassAnnotationValue() throws Exception
	{
		@TestAnnotation(value = 1)
		class TestClass
		{
			public int fld = 9;

			public void method1()
			{
			}
		}

		assertTestAnnotation(1, TestClass.class);
		assertTestAnnotationMethod(1, TestClass.class, "method1");
		assertTestAnnotationField(1, TestClass.class, "fld");
	}

	/**
	 * Annotation at method level.
	 */
	@Test
	public void testMethodAnnotationValue() throws Exception
	{
		class TestClass
		{
			public int fld = 9;

			@TestAnnotation(value = 2)
			public void method1()
			{
			}
		}

		assertTestAnnotationNull(TestClass.class);
		assertTestAnnotationMethod(2, TestClass.class, "method1");
		assertTestAnnotationFieldNull(TestClass.class, "fld");
	}

	/**
	 * Annotation at field level.
	 */
	@Test
	public void testFieldAnnotationValue() throws Exception
	{
		class TestClass
		{
			@TestAnnotation(value = 3)
			public int fld = 9;

			public void method1()
			{
			}
		}

		assertTestAnnotationNull(TestClass.class);
		assertTestAnnotationMethodNull(TestClass.class, "method1");
		assertTestAnnotationField(3, TestClass.class, "fld");
	}

	/**
	 * Annotation at (super)class level, method and field inherits.
	 */
	@Test
	public void testSuperClassAnnotationValue() throws Exception
	{
		@TestAnnotation(value = 4)
		class SuperClass
		{
			public int fld1 = 9;

			public void method1()
			{
			}

			public void method2()
			{
			}

			public void methodx(int x)
			{
			}
		}

		class SubClass extends SuperClass
		{
			public int fld2 = 10;

			@Override
			public void method2()
			{
				// override, class-level annotation is inherited
			}

			public void method3()
			{
				// not defined in class that has the annotation, does not inherit annotation
			}

			public void methodx(String x)
			{
				// same name as super but different signature, does not inherit annotation
			}
		}

		assertTestAnnotation(4, SubClass.class);
		assertTestAnnotationMethod(4, SubClass.class, "method1");
		assertTestAnnotationMethod(4, SubClass.class, "method2");
		assertTestAnnotationMethodNull(SubClass.class, "method3");

		assertTestAnnotationMethod(4, SubClass.class, "methodx", int.class);
		assertTestAnnotationMethodNull(SubClass.class, "methodx", String.class);

		assertTestAnnotationField(4, SubClass.class, "fld1");
		assertTestAnnotationFieldNull(SubClass.class, "fld2");
	}

	/**
	 * Annotation at (super)class level, redefined in subclass.
	 */
	@Test
	public void testSuperClassMethodAnnotationValue() throws Exception
	{
		@TestAnnotation(value = 4)
		class SuperClass
		{
			public int getX()
			{
				return -1;
			}

			public void setX(int x)
			{
			}

			public void setY()
			{
			}
		}

		@TestAnnotation(value = 5)
		class SubClass extends SuperClass
		{
			@Override
			public void setX(int x)
			{
			}
		}

		assertTestAnnotation(5, SubClass.class);
		assertTestAnnotationMethod(4, SuperClass.class, "setY");
		assertTestAnnotationMethod(4, SubClass.class, "getX");
		assertTestAnnotationMethod(5, SubClass.class, "setX", int.class);
		assertTestAnnotationMethod(4, SubClass.class, "setY");
	}

	/**
	 * Annotation at interface level, method inherits.
	 */
	@TestAnnotation(value = 5)
	interface TestInterface1
	{
		public void method1();

		public void methodx(int x);
	}

	@Test
	public void testInterfaceAnnotationValue() throws Exception
	{
		class TestClass implements TestInterface1
		{
			public int fld = 11;

			@Override
			public void method1()
			{
				// override, interface-level annotation is inherited
			}

			public void method2()
			{
				// no override, interface-level annotation is not inherited
			}

			public void methodx(int x)
			{
				// same name as interface annotation is inherited
			}

			public void methodx(String x)
			{
				// same name as interface but different signature, does not inherit annotation
			}
		}

		assertTestAnnotation(5, TestClass.class);
		assertTestAnnotationMethod(5, TestClass.class, "method1");
		assertTestAnnotationMethodNull(TestClass.class, "method2");

		assertTestAnnotationMethod(5, TestClass.class, "methodx", int.class);
		assertTestAnnotationMethodNull(TestClass.class, "methodx", String.class);

		assertTestAnnotationFieldNull(TestClass.class, "fld");
	}

	/**
	 * Annotation on subclass, inherited items do not receive annotation.
	 */
	@Test
	public void testSubClassAnnotationValue1() throws Exception
	{
		class SuperClass
		{
			public int fld1 = 12; // does not inherit annotation when used from SubClass

			public void method1()
			{
				// not overridden, does not inherit annotation when used from SubClass
			}

			public void method2()
			{
				// overridden, class-level annotation on SubClass is inherited
			}

			public void methodx(int x)
			{
				// same name as sub but different signature, does not inherit annotation on SubClass
			}
		}

		@TestAnnotation(value = 6)
		class SubClass extends SuperClass
		{
			public int fld2 = 10;

			@Override
			public void method2()
			{
			}

			public void method3()
			{
			}

			public void methodx(String x)
			{
			}
		}

		assertTestAnnotationNull(SuperClass.class);
		assertTestAnnotationMethodNull(SuperClass.class, "method1");
		assertTestAnnotationFieldNull(SuperClass.class, "fld1");

		assertTestAnnotation(6, SubClass.class);

		assertTestAnnotationMethodNull(SubClass.class, "method1");
		assertTestAnnotationMethod(6, SubClass.class, "method2");
		assertTestAnnotationMethod(6, SubClass.class, "method3");

		assertTestAnnotationMethod(6, SubClass.class, "methodx", String.class);

		assertTestAnnotationMethodNull(SubClass.class, "methodx", int.class);

		assertTestAnnotationFieldNull(SubClass.class, "fld1");
		assertTestAnnotationField(6, SubClass.class, "fld2");
	}

	@Test
	public void testSubClassAnnotationValue2() throws Exception
	{
		@TestAnnotation(value = 61)
		class SuperClass
		{
			public int fld1 = 12; // does not inherit annotation when used from SubClass

			public void method1()
			{
				// not overridden, does not inherit annotation when used from SubClass
			}

			public void method2()
			{
				// overridden, class-level annotation on SubClass is inherited
			}

			public void methodx(int x)
			{
				// same name as sub but different signature, does not inherit annotation on SubClass
			}
		}

		@TestAnnotation(value = 62)
		class SubClass extends SuperClass
		{
			public int fld2 = 10;

			@Override
			public void method2()
			{
			}

			public void method3()
			{
			}

			public void methodx(String x)
			{
			}
		}

		assertTestAnnotation(61, SuperClass.class);
		assertTestAnnotationMethod(61, SuperClass.class, "method1");
		assertTestAnnotationField(61, SuperClass.class, "fld1");

		assertTestAnnotation(62, SubClass.class);

		assertTestAnnotationMethod(61, SubClass.class, "method1");
		assertTestAnnotationMethod(62, SubClass.class, "method2");
		assertTestAnnotationMethod(62, SubClass.class, "method3");

		assertTestAnnotationMethod(62, SubClass.class, "methodx", String.class);
		assertTestAnnotationMethod(61, SubClass.class, "methodx", int.class);

		assertTestAnnotationField(61, SubClass.class, "fld1");
		assertTestAnnotationField(62, SubClass.class, "fld2");
	}

	/**
	 * Annotation on interface, only interface items receive annotation.
	 */
	@TestAnnotation(value = 7)
	public interface TestInterface2
	{
		public void method1();

		public void method2();

		public void method3();
	}

	@Test
	public void testInterfaceWithOverridesAnnotationValue() throws Exception
	{
		abstract class SuperClass implements TestInterface2
		{
			public void method1()
			{
			}

			public void method3()
			{
			}

			public void method4()
			{
			}

			public void method5()
			{
			}
		}

		class SubClass extends SuperClass
		{
			@Override
			public void method1()
			{
				// overridden and from interface: has annotation
			}

			public void method2()
			{
				// not overridden, from interface: has annotation
			}

			// method3: from super and from interface: has annotation

			@Override
			public void method4()
			{
				// overridden and not from interface: does not have annotation
			}

			// method5: from super and not from interface: does not have annotation

			public void method6()
			{
				// not overridden and not from interface: does not have annotation
			}
		}

		assertTestAnnotation(7, SuperClass.class);
		assertTestAnnotation(7, SubClass.class);

		assertTestAnnotationMethod(7, SubClass.class, "method1");
		assertTestAnnotationMethod(7, SubClass.class, "method2");
		assertTestAnnotationMethod(7, SubClass.class, "method3");

		assertTestAnnotationMethodNull(SubClass.class, "method4");
		assertTestAnnotationMethodNull(SubClass.class, "method5");
		assertTestAnnotationMethodNull(SubClass.class, "method6");
	}

	/** 
	 * Annotation on interface, only interface items receive annotation.
	 */
	public interface TestInterfaceA extends TestInterfaceB
	{
		public void methodA1();

		@TestAnnotation(value = 100)
		public void methodB1();
	}

	@TestAnnotation(value = 10)
	public interface TestInterfaceB
	{
		public void methodB1();

		public void methodB2();
	}

	@Test
	public void testInterfaceExtendsWithOverridesAnnotationValue1() throws Exception
	{
		class TestClassB implements TestInterfaceB
		{
			public void methodB1()
			{
			}

			public void methodB2()
			{
			}
		}

		class TestClassA extends TestClassB implements TestInterfaceA
		{
			public void methodA1()
			{
			}
		}

		assertTestAnnotation(10, TestClassA.class);
		assertTestAnnotation(10, TestClassB.class);

		assertTestAnnotationMethodNull(TestClassA.class, "methodA1");

		assertTestAnnotationMethod(100, TestClassA.class, "methodB1");
		assertTestAnnotationMethod(10, TestClassA.class, "methodB2");

		assertTestAnnotationMethod(10, TestClassB.class, "methodB1");
		assertTestAnnotationMethod(10, TestClassB.class, "methodB2");
	}

	/** 
	 * Annotation on sub-interface, only interface items receive annotation.
	 */
	public interface TestInterfaceASub extends TestInterfaceASuper
	{
	}

	public interface TestInterfaceASuper extends TestInterfaceBSuper
	{
		public void methodA1();

		@TestAnnotation(value = 200)
		public void methodB1();
	}

	public interface TestInterfaceBSub extends TestInterfaceBSuper
	{
	}

	@TestAnnotation(value = 20)
	public interface TestInterfaceBSuper
	{
		public void methodB1();

		public void methodB2();
	}

	@Test
	public void testInterfaceExtendsWithOverridesAnnotationValue2() throws Exception
	{
		class TestClassB implements TestInterfaceBSub
		{
			public void methodB1()
			{
			}

			public void methodB2()
			{
			}
		}

		class TestClassA extends TestClassB implements TestInterfaceASub
		{
			public void methodA1()
			{
			}
		}

		assertTestAnnotation(20, TestClassA.class);
		assertTestAnnotation(20, TestClassB.class);

		assertTestAnnotationMethodNull(TestClassA.class, "methodA1");

		assertTestAnnotationMethod(200, TestClassA.class, "methodB1");
		assertTestAnnotationMethod(20, TestClassA.class, "methodB2");

		assertTestAnnotationMethod(20, TestClassB.class, "methodB1");
		assertTestAnnotationMethod(20, TestClassB.class, "methodB2");
	}

	/**
	 * Value is defined in both interface and class, class should override interface
	 */

	@TestAnnotation(value = 8)
	interface TestInterface3
	{
		public void method1();

		public void method2();
	}

	@Test
	public void testClassOverridesInterface() throws Exception
	{
		@TestAnnotation(value = 88)
		class TestClass implements TestInterface3
		{
			@TestAnnotation(value = 888)
			public void method1()
			{
				// value overridden at method level
			}

			public void method2()
			{
				// value not overridden use at class level
			}
		}

		assertTestAnnotation(88, TestClass.class);
		assertTestAnnotationMethod(888, TestClass.class, "method1");
		assertTestAnnotationMethod(88, TestClass.class, "method2");
	}

	@TestAnnotation(value = 2)
	interface InterfaceOne
	{
	}

	@TestAnnotation(value = 3)
	interface InterfaceTwo
	{
	}

	@Test
	public void testInterfaceAnnotationPriority() throws Exception
	{
		class TestClass implements InterfaceOne, InterfaceTwo
		{
		}

		assertTestAnnotation(2, TestClass.class);
	}


	@Test
	public void testExtendsClassInterfaceAnnotationPriority() throws Exception
	{
		@TestAnnotation(value = 4)
		abstract class TestClassA implements InterfaceOne
		{
		}

		class TestClassB extends TestClassA implements InterfaceTwo
		{
		}

		assertTestAnnotation(3, TestClassB.class);
	}

	@TestAnnotation(value = 5)
	interface IPredefinedTestConstants
	{
		public static String TEST_CONSTANT = "testconstant";
	}

	@Test
	public void testConstantsInAbstractSuperClassFromInterface() throws Exception
	{
		abstract class AbstractConstants implements IPredefinedTestConstants
		{
		}

		class ConcreteConstants extends AbstractConstants
		{
		}

		assertTestAnnotationField(5, ConcreteConstants.class, "TEST_CONSTANT");
	}

	@Test
	public void testParseClientSupport()
	{
		assertSame(ClientSupport.wc, ClientSupport.fromString("wc"));
		assertSame(ClientSupport.sc, ClientSupport.fromString("sc"));
		assertSame(ClientSupport.mc, ClientSupport.fromString("mc"));
		assertSame(ClientSupport.wc_sc, ClientSupport.fromString("wc,sc"));
		assertSame(ClientSupport.wc_sc, ClientSupport.fromString("sc,wc"));
		assertSame(ClientSupport.mc_wc, ClientSupport.fromString("mc,wc"));
		assertSame(ClientSupport.mc_wc, ClientSupport.fromString("wc,mc"));
		assertSame(ClientSupport.mc_wc_sc, ClientSupport.fromString("wc,mc,sc"));
	}

	@Test
	public void testClientSupportToAttribute()
	{
		assertEquals("mc", ClientSupport.mc.toAttribute());
		assertEquals("wc", ClientSupport.wc.toAttribute());
		assertEquals("sc", ClientSupport.sc.toAttribute());
		assertFalse("sc".equals(ClientSupport.mc_wc_sc.toAttribute()));
		assertFalse("mc".equals(ClientSupport.mc_wc_sc.toAttribute()));
		assertFalse("wc".equals(ClientSupport.mc_wc_sc.toAttribute()));
		assertTrue(ClientSupport.mc_wc_sc.toAttribute().indexOf("mc") >= 0);
		assertTrue(ClientSupport.mc_wc_sc.toAttribute().indexOf("wc") >= 0);
		assertTrue(ClientSupport.mc_wc_sc.toAttribute().indexOf("sc") >= 0);
	}

	@Test
	public void testSupportsClientSupport()
	{
		assertTrue(ClientSupport.sc.supports(ClientSupport.sc));
		assertFalse(ClientSupport.sc.supports(ClientSupport.mc));
		assertTrue(ClientSupport.mc_sc.supports(ClientSupport.mc));
		assertFalse(ClientSupport.mc_sc.supports(ClientSupport.mc_wc));
		assertTrue(ClientSupport.mc_wc_sc.supports(ClientSupport.mc));
		assertTrue(ClientSupport.mc_wc_sc.supports(ClientSupport.wc));
		assertTrue(ClientSupport.mc_wc_sc.supports(ClientSupport.sc));
	}

	@Test
	public void testHasSupportClientSupport()
	{
		assertFalse(ClientSupport.sc.hasSupport(null));
		assertTrue(ClientSupport.sc.hasSupport(ClientSupport.sc));
		assertFalse(ClientSupport.sc.hasSupport(ClientSupport.mc));
		assertFalse(ClientSupport.mc.hasSupport(ClientSupport.sc));
		assertTrue(ClientSupport.mc_sc.hasSupport(ClientSupport.mc));
		assertTrue(ClientSupport.mc.hasSupport(ClientSupport.mc_sc));
		assertTrue(ClientSupport.mc_sc.hasSupport(ClientSupport.mc_wc));
		assertTrue(ClientSupport.mc_wc_sc.hasSupport(ClientSupport.mc));
		assertTrue(ClientSupport.sc.hasSupport(ClientSupport.mc_wc_sc));
		assertTrue(ClientSupport.mc_wc_sc.hasSupport(ClientSupport.sc));
		assertFalse(ClientSupport.mc.hasSupport(ClientSupport.wc_sc));
		assertFalse(ClientSupport.wc_sc.hasSupport(ClientSupport.mc));
	}

	@Test
	public void testUnionClientSupport()
	{
		assertSame(ClientSupport.sc, ClientSupport.sc.union(null));
		assertSame(ClientSupport.mc_sc, ClientSupport.sc.union(ClientSupport.mc));
		assertSame(ClientSupport.mc_sc, ClientSupport.mc.union(ClientSupport.sc));
		assertSame(ClientSupport.mc_wc_sc, ClientSupport.mc_sc.union(ClientSupport.wc_sc));
	}

	@Test
	public void testRemoveClientSupport()
	{
		assertSame(ClientSupport.sc, ClientSupport.sc.remove(null));
		assertSame(ClientSupport.sc, ClientSupport.sc.remove(ClientSupport.mc));
		assertSame(ClientSupport.sc, ClientSupport.mc_sc.remove(ClientSupport.mc));
		assertSame(ClientSupport.None, (ClientSupport.mc_sc.remove(ClientSupport.mc_sc)));
		assertSame(ClientSupport.None, (ClientSupport.mc_sc.remove(ClientSupport.mc_wc_sc)));
		assertSame(ClientSupport.sc, ClientSupport.mc_sc.remove(ClientSupport.mc_wc));
	}

	@Test
	public void testIntersectClientSupport()
	{
		assertNull(ClientSupport.mc_sc.intersect(null));
		assertSame(ClientSupport.None, (ClientSupport.mc_sc.intersect(ClientSupport.wc)));
		assertSame(ClientSupport.mc, ClientSupport.mc_sc.intersect(ClientSupport.mc_wc));
		assertSame(ClientSupport.mc, ClientSupport.mc.intersect(ClientSupport.mc_wc));
		assertSame(ClientSupport.mc, ClientSupport.mc_wc.intersect(ClientSupport.mc));
		assertSame(ClientSupport.wc_sc, ClientSupport.mc_wc_sc.intersect(ClientSupport.wc_sc));
	}
}
