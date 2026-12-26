// Isolated loopback fixture for the Android JVM integration test. Never opens the primary database.
import { makeServer } from './main.mjs';
import { Store } from './store.mjs';
makeServer(new Store(':memory:'), {clientToken:'fixture-phone',adminToken:'fixture-admin'})
  .listen(18787,'127.0.0.1',()=>console.log('Test workspace on 127.0.0.1:18787'));
