package edu.kit.ifv.domain.simulation.parser.binary

import edu.kit.ifv.binary.DefaultSimplifiableBinaryWriter
import edu.kit.ifv.domain.shared.location.StandardLocation

val BinaryLocationWriter get() = DefaultSimplifiableBinaryWriter<StandardLocation>(0)
