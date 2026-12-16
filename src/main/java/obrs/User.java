package obrs;

import static obrs.Database.*;

import org.springframework.stereotype.*;

abstract class User {
  final long id;
  final String name;

  User(long id, String name) {
    this.id = id;
    this.name = name;
  }
}

class Customer extends User {
  Customer(long id, String name) {
    super(id, name);
  }
}

class Administrator extends User {
  Administrator(long id, String name) {
    super(id, name);
  }
}
