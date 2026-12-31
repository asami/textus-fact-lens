package org.simplemodeling.textus.factlens.drools.impl

import org.goldenport.cncf.component.Component
import org.simplemodeling.textus.factlens.drools.DroolsProviderComponent

final class ComponentFactory extends Component.BundleFactory {
  def primaryFactory: Component.PrimaryComponentFactory = DroolsProviderComponent.primaryFactory
}
