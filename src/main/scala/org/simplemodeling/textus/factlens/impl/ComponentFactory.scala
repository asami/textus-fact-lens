package org.simplemodeling.textus.factlens.impl

import org.goldenport.cncf.component.Component
import org.simplemodeling.textus.factlens.FactLensRuntime

final class ComponentFactory extends Component.BundleFactory {
  def primaryFactory: Component.PrimaryComponentFactory =
    FactLensRuntime.Factory.primaryFactory
}
